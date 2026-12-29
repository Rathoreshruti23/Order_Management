package com.shrunity.Itfirm;

import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.entity.User;
import io.restassured.RestAssured;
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
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class PasswordResetApiTests {

	private static final String EMAIL = "shopper@example.com";

	@LocalServerPort
	private int port;
	@Autowired
	private UserRepository userRepository;
	@MockitoBean
	private JavaMailSender mailSender;

	@BeforeEach
	void setup() {
		RestAssured.port = port;
		post("register", Map.of("fullName", "Test", "email", EMAIL, "password", "oldsecret1")).statusCode(200);
		verify(mailSender, timeout(5000)).send(any(SimpleMailMessage.class)); // confirm your address
		clearInvocations(mailSender);
	}

	@AfterEach
	void cleanUp() {
		userRepository.deleteAll();
	}

	private ValidatableResponse post(String path, Map<String, String> body) {
		return given().port(port).contentType(ContentType.JSON).body(body).post("/api/auth/" + path).then();
	}

	private ValidatableResponse login(String password) {
		return post("login", Map.of("email", EMAIL, "password", password));
	}

	private ValidatableResponse reset(String token, String password) {
		return post("reset-password", Map.of("token", token, "password", password));
	}

	private void ask(String email) {
		post("forgot-password", Map.of("email", email)).statusCode(202).body(emptyString());
	}

	/** Waits for the number of emails sent so far and returns the token in the latest. */
	private String tokenFromEmail(int emails) {
		ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender, timeout(5000).times(emails)).send(sent.capture());
		SimpleMailMessage message = sent.getValue();
		assertArrayEquals(new String[]{EMAIL}, message.getTo());
		Matcher link = Pattern.compile("http://localhost:5173/reset-password#token=([\\w-]{43})\\s").matcher(message.getText());
		assertTrue(link.find(), message.getText());
		return link.group(1);
	}

	private void requestedAgo(Duration ago) {
		User user = userRepository.findByEmail(EMAIL).orElseThrow();
		user.setResetRequestedAt(Instant.now().minus(ago));
		userRepository.save(user);
	}

	@Test
	void linkChangesThePasswordOnceAndEndsSessions() {
		String session = login("oldsecret1").statusCode(200).extract().path("token");
		ask(" " + EMAIL + " ");
		String token = tokenFromEmail(1);
		assertNotEquals(token, userRepository.findByEmail(EMAIL).orElseThrow().getResetTokenHash());
		login("oldsecret1").statusCode(200); // asking changes nothing by itself

		assertFalse(userRepository.findByEmail(EMAIL).orElseThrow().isEmailConfirmed());
		reset(token, "newsecret2").statusCode(204);
		assertTrue(userRepository.findByEmail(EMAIL).orElseThrow().isEmailConfirmed()); // the link proved it
		login("oldsecret1").statusCode(401);
		given().header("Authorization", "Bearer " + session).get("/api/auth/me").then().statusCode(401);
		String fresh = login("newsecret2").statusCode(200).extract().path("token");
		given().header("Authorization", "Bearer " + fresh).get("/api/auth/me").then().statusCode(200);

		reset(token, "another333").statusCode(400).body("error", containsString("already used"));
	}

	@Test
	void unknownAddressGetsTheSameAnswerAndNoEmail() {
		ask("nobody@example.com");
		ask("");
		verify(mailSender, after(700).never()).send(any(SimpleMailMessage.class));
	}

	@Test
	void linkExpires() {
		ask(EMAIL);
		String token = tokenFromEmail(1);
		requestedAgo(Duration.ofMinutes(31));
		reset(token, "newsecret2").statusCode(400);
		login("oldsecret1").statusCode(200);
	}

	@Test
	void askingAgainWaitsAMinuteThenReplacesTheLink() {
		ask(EMAIL);
		String first = tokenFromEmail(1);
		ask(EMAIL);
		verify(mailSender, after(700).times(1)).send(any(SimpleMailMessage.class));

		requestedAgo(Duration.ofMinutes(2));
		ask(EMAIL);
		String second = tokenFromEmail(2);
		reset(first, "newsecret2").statusCode(400);
		reset(second, "newsecret2").statusCode(204);
	}

	@Test
	void badPasswordsAndTokensAreRefused() {
		ask(EMAIL);
		String token = tokenFromEmail(1);
		for (String weak : new String[]{"", "short1", "lettersonly", "12345678", "a1" + "x".repeat(71)}) {
			reset(token, weak).statusCode(400).body("error", notNullValue());
		}
		reset("", "newsecret2").statusCode(400);
		reset("made-up", "newsecret2").statusCode(400);
		post("reset-password", Map.of()).statusCode(400);
		reset(token, "newsecret2").statusCode(204); // refused passwords didn't use up the link
	}

	@Test
	void linkUsedTwiceAtOnceWorksOnce() {
		ask(EMAIL);
		String token = tokenFromEmail(1);
		long worked = IntStream.range(0, 6).parallel()
				.filter(i -> reset(token, "newsecret" + i).extract().statusCode() == 204).count();
		assertEquals(1, worked);
	}
}
