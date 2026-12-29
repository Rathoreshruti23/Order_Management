package com.shrunity.Itfirm;

import com.shrunity.Itfirm.Repository.NewsletterRepository;
import com.shrunity.Itfirm.Repository.SubscriberRepository;
import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.Service.NewsletterJob;
import com.shrunity.Itfirm.Service.NewsletterService;
import com.shrunity.Itfirm.entity.Newsletter;
import com.shrunity.Itfirm.entity.Role;
import com.shrunity.Itfirm.entity.Subscriber;
import com.shrunity.Itfirm.entity.User;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import jakarta.mail.MessagingException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.SocketTimeoutException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class NewsletterApiTests {

	private static final Map<String, String> SALE = Map.of("subject", "Sale starts Friday", "text", "Up to 40% off.\nSee you there!");

	@LocalServerPort
	private int port;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private SubscriberRepository subscriberRepository;
	@Autowired
	private NewsletterRepository newsletterRepository;
	@Autowired
	private NewsletterJob job;
	@Autowired
	private NewsletterService newsletterService;
	@MockitoBean
	private JavaMailSender mailSender;

	private String admin;
	private final List<SimpleMailMessage> delivered = new ArrayList<>();
	private final Set<String> broken = new HashSet<>();
	private final Set<String> noAnswer = new HashSet<>();
	private int dailyLimit = Integer.MAX_VALUE;
	private boolean serverDown;

	@BeforeEach
	void setup() {
		Map<String, String> account = Map.of("fullName", "Boss", "email", "boss@example.com", "password", "secret123");
		post("auth/register", null, account).statusCode(200);
		User user = userRepository.findByEmail("boss@example.com").orElseThrow();
		user.setRole(Role.ROLE_ADMIN);
		userRepository.save(user);
		admin = post("auth/login", null, account).extract().path("token");
		verify(mailSender, timeout(5000)).send(any(SimpleMailMessage.class)); // the one to confirm the account
		clearInvocations(mailSender);
		doAnswer(call -> {
			SimpleMailMessage message = call.getArgument(0);
			if (serverDown || broken.contains(message.getTo()[0])) {
				throw new MailSendException("No");
			}
			if (delivered.size() >= dailyLimit) {
				throw new MailSendException("Daily limit reached");
			}
			delivered.add(message);
			if (noAnswer.contains(message.getTo()[0])) {
				throw new MailSendException(Map.of(message, new MessagingException("No answer", new SocketTimeoutException())));
			}
			return null;
		}).when(mailSender).send(any(SimpleMailMessage.class));
	}

	@AfterEach
	void cleanUp() {
		subscriberRepository.deleteAll();
		newsletterRepository.deleteAll();
		userRepository.deleteAll();
		ReflectionTestUtils.setField(newsletterService, "pausedUntil", Instant.MIN);
	}

	private ValidatableResponse post(String path, String token, Map<String, ?> body) {
		var request = given().port(port).contentType(ContentType.JSON).body(body);
		return (token == null ? request : request.header("Authorization", "Bearer " + token)).post("/api/" + path).then();
	}

	private ValidatableResponse list() {
		return given().port(port).header("Authorization", "Bearer " + admin).get("/api/admin/newsletters").then().statusCode(200);
	}

	private void addSubscribers(int count) {
		IntStream.range(0, count).forEach(i -> {
			Subscriber s = new Subscriber("s" + i + "@example.com", "token-" + i, null, Instant.now());
			s.setConfirmed(true);
			subscriberRepository.save(s);
		});
	}

	private List<String> recipients() {
		return delivered.stream().map(m -> m.getTo()[0]).sorted().toList();
	}

	private static String token(SimpleMailMessage message, String page) {
		String text = message.getText();
		assertTrue(text.contains("http://localhost:5173/newsletter/" + page + "#token="), text);
		return text.replaceAll("(?s).*#token=([\\w-]+).*", "$1");
	}

	/** As if the last failures were a while ago. */
	private void waitAfterFailures() {
		subscriberRepository.findAll().stream().filter(s -> s.getFailedAt() != null).forEach(s -> {
			s.setFailedAt(s.getFailedAt().minus(Duration.ofMinutes(61)));
			subscriberRepository.save(s);
		});
		ReflectionTestUtils.setField(newsletterService, "pausedUntil", Instant.MIN);
	}

	private void age(int hours) {
		newsletterRepository.findAll().forEach(n -> {
			for (String field : List.of("createdAt", "lastSentAt")) {
				Instant at = (Instant) ReflectionTestUtils.getField(n, field);
				ReflectionTestUtils.setField(n, field, at == null ? null : at.minus(Duration.ofHours(hours)));
			}
			newsletterRepository.save(n);
		});
	}

	@Test
	void joinReadAndLeave() {
		post("newsletter/subscribe", null, Map.of("email", " Asha@Example.com ")).statusCode(202);
		ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender, timeout(5000)).send(sent.capture());
		assertArrayEquals(new String[]{"asha@example.com"}, sent.getValue().getTo());
		String token = token(sent.getValue(), "confirm");
		list().body("subscribers", equalTo(0)).body("available", equalTo(true));
		post("newsletter/confirm", null, Map.of("token", token)).statusCode(204);
		post("newsletter/confirm", null, Map.of("token", token)).statusCode(204);
		list().body("subscribers", equalTo(1));
		delivered.clear();

		post("admin/newsletters", admin, SALE).statusCode(202).body("finishedAt", nullValue());
		post("admin/newsletters", admin, SALE).statusCode(400).body("error", containsString("already sent"));
		job.run();
		job.run();
		assertEquals(List.of("asha@example.com"), recipients());
		assertEquals("Sale starts Friday", delivered.get(0).getSubject());
		assertTrue(delivered.get(0).getText().startsWith(SALE.get("text")));
		list().body("newsletters[0].sent", equalTo(1)).body("newsletters[0].failed", equalTo(0))
				.body("newsletters[0].finishedAt", notNullValue());

		String leave = token(delivered.get(0), "unsubscribe");
		post("newsletter/unsubscribe", null, Map.of("token", token)).statusCode(400); // people forward newsletters, not this one
		assertEquals(1, subscriberRepository.count());
		post("newsletter/unsubscribe", null, Map.of("token", leave)).statusCode(204);
		post("newsletter/unsubscribe", null, Map.of("token", leave)).statusCode(400).body("error", containsString("already unsubscribed"));
		assertEquals(0, subscriberRepository.count());

		// Joining again keeps the links in old newsletters working
		post("newsletter/subscribe", null, Map.of("email", "asha@example.com")).statusCode(202);
		verify(mailSender, timeout(5000).times(3)).send(any(SimpleMailMessage.class));
		post("newsletter/unsubscribe", null, Map.of("token", leave)).statusCode(204);
		assertEquals(0, subscriberRepository.count());
	}

	@Test
	void askingAgainSendsFewLinksAndNoneToSubscribers() {
		Map<String, String> asha = Map.of("email", "asha@example.com");
		post("newsletter/subscribe", null, asha).statusCode(202);
		verify(mailSender, timeout(5000)).send(any(SimpleMailMessage.class));
		post("newsletter/subscribe", null, asha).statusCode(202);
		verify(mailSender, after(400).times(1)).send(any(SimpleMailMessage.class));

		for (int links : List.of(2, 3, 3, 3)) { // three in all, on different days
			aDayLater();
			post("newsletter/subscribe", null, asha).statusCode(202);
			verify(mailSender, after(300).times(links)).send(any(SimpleMailMessage.class));
		}

		Subscriber s = subscriberRepository.findAll().get(0);
		s.setLinksSent(1);
		s.setConfirmed(true);
		subscriberRepository.save(s);
		post("newsletter/subscribe", null, asha).statusCode(202);
		verify(mailSender, after(300).times(3)).send(any(SimpleMailMessage.class));
	}

	private void aDayLater() {
		Subscriber s = subscriberRepository.findAll().get(0);
		s.setRequestedAt(s.getRequestedAt().minus(Duration.ofHours(25)));
		subscriberRepository.save(s);
	}

	@Test
	void aLinkThatCouldNotBeSentDoesNotCount() throws InterruptedException {
		serverDown = true;
		post("newsletter/subscribe", null, Map.of("email", "asha@example.com")).statusCode(202);
		for (int i = 0; i < 50 && subscriberRepository.findAll().stream().noneMatch(s -> s.getLinksSent() == 0); i++) {
			Thread.sleep(100);
		}
		Subscriber s = subscriberRepository.findAll().get(0);
		assertEquals(0, s.getLinksSent());
		assertTrue(s.getRequestedAt().isBefore(Instant.now().minus(Duration.ofHours(23))));
	}

	@Test
	void unconfirmedPeopleGetNothingAndAreForgotten() {
		addSubscribers(1);
		Subscriber late = subscriberRepository.save(new Subscriber("late@example.com", "t-late", "late", Instant.now()));
		post("admin/newsletters", admin, SALE).statusCode(202);
		job.run();
		assertEquals(List.of("s0@example.com"), recipients());
		// Joining now doesn't bring earlier newsletters
		post("newsletter/confirm", null, Map.of("token", "late")).statusCode(204);
		job.run();
		assertEquals(1, delivered.size());

		late = subscriberRepository.save(new Subscriber("never@example.com", "t-never", "never", Instant.now().minus(Duration.ofDays(8))));
		post("newsletter/confirm", null, Map.of("token", "never")).statusCode(400).body("error", containsString("no longer works"));
		job.run();
		assertFalse(subscriberRepository.existsById(late.getId()));
		assertEquals(2, subscriberRepository.count());
	}

	@Test
	void aBrokenAddressDoesNotStopTheOthers() {
		addSubscribers(150);
		broken.add("s1@example.com");
		post("admin/newsletters", admin, SALE).statusCode(202);
		job.run();
		assertEquals(149, new HashSet<>(recipients()).size());
		assertEquals(149, delivered.size());
		list().body("newsletters[0].sent", equalTo(149)).body("newsletters[0].finishedAt", nullValue());
		age(47);
		job.run();
		list().body("newsletters[0].finishedAt", nullValue());
		age(2); // two days without reaching anyone
		job.run();
		list().body("newsletters[0].failed", equalTo(1)).body("newsletters[0].finishedAt", notNullValue());
	}

	@Test
	void continuesWhenTheMailServerIsBackWithoutSendingTwice() {
		addSubscribers(10);
		post("admin/newsletters", admin, SALE).statusCode(202);
		serverDown = true;
		job.run();
		verify(mailSender, times(3)).send(any(SimpleMailMessage.class)); // it doesn't try everyone
		serverDown = false;
		job.run();
		assertEquals(0, delivered.size()); // gives the mail server a break
		waitAfterFailures();
		job.run();
		assertEquals(10, delivered.size());
		assertEquals(10, new HashSet<>(recipients()).size());
		list().body("newsletters[0].sent", equalTo(10)).body("newsletters[0].failed", equalTo(0))
				.body("newsletters[0].finishedAt", notNullValue());
	}

	@Test
	void doesNotSendAgainWhenItMayHaveArrived() {
		addSubscribers(3);
		noAnswer.add("s1@example.com");
		post("admin/newsletters", admin, SALE).statusCode(202);
		job.run();
		waitAfterFailures();
		job.run();
		assertEquals(List.of("s0@example.com", "s1@example.com", "s2@example.com"), recipients());
		list().body("newsletters[0].sent", equalTo(2)).body("newsletters[0].failed", equalTo(1))
				.body("newsletters[0].finishedAt", notNullValue());
	}

	@Test
	void aSecondNewsletterDoesNotReplaceOneThatIsHeldUp() {
		addSubscribers(6);
		broken.addAll(List.of("s0@example.com", "s1@example.com", "s2@example.com"));
		post("admin/newsletters", admin, SALE).statusCode(202);
		post("admin/newsletters", admin, Map.of("subject", "Second", "text", "Hi")).statusCode(202);
		job.run();
		assertEquals(0, delivered.size());
		ReflectionTestUtils.setField(newsletterService, "pausedUntil", Instant.MIN);
		job.run();
		// Those who got the first also get the second, and the broken addresses don't hold that up
		assertEquals(List.of("s3@example.com", "s3@example.com", "s4@example.com", "s4@example.com", "s5@example.com",
				"s5@example.com"), recipients());
		assertEquals(List.of("Sale starts Friday", "Second"), delivered.stream()
				.filter(m -> m.getTo()[0].equals("s3@example.com")).map(SimpleMailMessage::getSubject).toList());
		age(49);
		broken.clear();
		waitAfterFailures();
		job.run();
		assertEquals(12, delivered.size());
		list().body("newsletters.finishedAt", everyItem(notNullValue())).body("newsletters.sent", everyItem(equalTo(6)));
	}

	@Test
	void keepsGoingForDaysWhileItReachesPeople() {
		addSubscribers(9);
		post("admin/newsletters", admin, SALE).statusCode(202);
		for (int day = 1; day <= 3; day++) {
			dailyLimit = day * 3;
			job.run();
			assertEquals(day * 3, delivered.size());
			waitAfterFailures();
			age(25);
		}
		job.run();
		list().body("newsletters[0].sent", equalTo(9)).body("newsletters[0].failed", equalTo(0))
				.body("newsletters[0].finishedAt", notNullValue());
	}

	@Test
	void testGoesToTheAdminOnly() {
		addSubscribers(2);
		post("admin/newsletters/test", admin, SALE).statusCode(202);
		verify(mailSender, timeout(5000)).send(any(SimpleMailMessage.class));
		job.run();
		assertEquals(List.of("boss@example.com"), recipients());
		assertEquals("Test: Sale starts Friday", delivered.get(0).getSubject());
	}

	@Test
	void refusesWhatItCannotSend() {
		post("admin/newsletters", admin, SALE).statusCode(400).body("error", containsString("Nobody"));
		addSubscribers(1);
		post("admin/newsletters", admin, Map.of("subject", " ", "text", "Hi")).statusCode(400);
		post("admin/newsletters", admin, Map.of("subject", "Hi")).statusCode(400);
		post("admin/newsletters", admin, Map.of("subject", "Hi\nBcc: x@example.com", "text", "Hi")).statusCode(400);
		post("admin/newsletters", admin, Map.of("subject", "Hi", "text", "x".repeat(10_001))).statusCode(400);
		for (String email : List.of("", "asha", "a b@example.com", "a@example.com,b@example.com", "a@example.com\nBcc:b@example.com", "asha@ex\u00e4mple.com", "\u00e4sha@example.com",
				"x".repeat(250) + "@example.com")) {
			post("newsletter/subscribe", null, Map.of("email", email)).statusCode(400).body("error", containsString("valid email"));
		}
		post("newsletter/subscribe", null, Map.of()).statusCode(400);
		post("newsletter/confirm", null, Map.of()).statusCode(400);
		post("newsletter/unsubscribe", null, Map.of()).statusCode(400);
	}

	@Test
	void onlyAdminsCanSend() {
		Map<String, String> account = Map.of("fullName", "Asha", "email", "asha@example.com", "password", "secret123");
		post("auth/register", null, account).statusCode(200);
		String shopper = post("auth/login", null, account).extract().path("token");
		post("admin/newsletters", shopper, SALE).statusCode(403);
		post("admin/newsletters/test", shopper, SALE).statusCode(403);
		post("admin/newsletters", null, SALE).statusCode(401);
	}
}
