package com.shrunity.Itfirm;

import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.entity.User;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class EmailConfirmationApiTests {

	private static final String EMAIL = "shopper@example.com";
	private static final Map<String, String> ACCOUNT =
			Map.of("fullName", "Win a prize at evil.example", "email", EMAIL, "password", "secret123");

	@LocalServerPort
	private int port;
	@Autowired
	private UserRepository userRepository;
	@MockitoBean
	private JavaMailSender mailSender;

	private String session;

	@BeforeEach
	void signUp() {
		post("register", null, ACCOUNT).statusCode(200);
		session = post("login", null, ACCOUNT).statusCode(200).body("user.confirmEmail", equalTo(true)).extract().path("token");
	}

	@AfterEach
	void cleanUp() {
		userRepository.deleteAll();
	}

	private ValidatableResponse post(String path, String token, Map<String, String> body) {
		var request = given().port(port).contentType(ContentType.JSON).body(body);
		return (token == null ? request : request.header("Authorization", "Bearer " + token)).post("/api/auth/" + path).then();
	}

	private ValidatableResponse confirm(String token) {
		return post("confirm-email", null, Map.of("token", token));
	}

	private void assertAsked(boolean asked) {
		given().port(port).header("Authorization", "Bearer " + session).get("/api/auth/me")
				.then().statusCode(200).body("confirmEmail", equalTo(asked));
	}

	private String tokenFromEmail(int emails) {
		ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender, timeout(5000).times(emails)).send(sent.capture());
		String text = sent.getValue().getText();
		assertArrayEquals(new String[]{EMAIL}, sent.getValue().getTo());
		assertFalse(text.contains("prize"), text); // nothing typed at sign-up reaches the address
		Matcher link = Pattern.compile("http://localhost:5173/confirm-email#token=([\\w-]{43})\\s").matcher(text);
		assertTrue(link.find(), text);
		return link.group(1);
	}

	private void askedAgo(Duration ago) {
		User user = userRepository.findByEmail(EMAIL).orElseThrow();
		user.setConfirmRequestedAt(Instant.now().minus(ago));
		userRepository.save(user);
	}

	@Test
	void linkConfirmsTheAddressAndCanBeOpenedAgain() {
		String token = tokenFromEmail(1);
		confirm(token).statusCode(204);
		assertAsked(false);
		askedAgo(Duration.ofDays(3));
		confirm(token).statusCode(204);
		// Nothing left to send
		post("resend-confirmation", session, Map.of()).statusCode(202);
		verify(mailSender, after(400).times(1)).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));
	}

	@Test
	void expiredOrUnknownLinksAreRefused() {
		String token = tokenFromEmail(1);
		askedAgo(Duration.ofHours(25));
		confirm(token).statusCode(400).body("error", containsString("expired"));
		confirm("made-up").statusCode(400);
		confirm("").statusCode(400);
		post("confirm-email", null, Map.of()).statusCode(400);
		assertAsked(true);
	}

	@Test
	void askingAgainWaitsAMinuteThenReplacesTheLink() {
		String first = tokenFromEmail(1);
		post("resend-confirmation", session, Map.of()).statusCode(400).body("error", containsString("Wait a minute"));
		askedAgo(Duration.ofMinutes(2));
		post("resend-confirmation", session, Map.of()).statusCode(202);
		String second = tokenFromEmail(2);
		confirm(first).statusCode(400);
		confirm(second).statusCode(204);
	}

	@Test
	void askingManyTimesAtOnceSendsOneEmail() throws Exception {
		tokenFromEmail(1);
		ExecutorService attacker = Executors.newFixedThreadPool(8);
		try {
			for (int round = 1; round <= 10; round++) { // it depends on timing, so try a few times
				askedAgo(Duration.ofMinutes(2));
				CyclicBarrier together = new CyclicBarrier(8);
				List<Future<Integer>> requests = IntStream.range(0, 8).mapToObj(i -> attacker.submit(() -> {
					together.await();
					return post("resend-confirmation", session, Map.of()).extract().statusCode();
				})).toList();
				int sent = 0;
				for (Future<Integer> request : requests) {
					sent += request.get() == 202 ? 1 : 0;
				}
				assertEquals(1, sent, "Emails sent in round " + round);
			}
		} finally {
			attacker.shutdownNow();
		}
		confirm(tokenFromEmail(11)).statusCode(204);
	}

	@Test
	void onlyTheSignedInCustomerCanAskAgain() {
		post("resend-confirmation", null, Map.of()).statusCode(401);
	}
}
