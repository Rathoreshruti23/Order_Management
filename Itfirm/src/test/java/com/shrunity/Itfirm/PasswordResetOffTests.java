package com.shrunity.Itfirm;

import com.shrunity.Itfirm.Repository.UserRepository;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;

/** Without a mail server, as in prod before one is set up. An empty setting counts as none. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "spring.mail.host=")
@ActiveProfiles("test")
class PasswordResetOffTests {

	@LocalServerPort
	private int port;

	@Autowired
	private UserRepository userRepository;

	@Test
	void customersAreNotAskedToConfirmTheirAddress() {
		Map<String, String> account = Map.of("fullName", "Test", "email", "shopper@example.com", "password", "secret123");
		given().port(port).contentType(ContentType.JSON).body(account).post("/api/auth/register").then().statusCode(200);
		given().port(port).contentType(ContentType.JSON).body(account).post("/api/auth/login")
				.then().statusCode(200).body("user.confirmEmail", equalTo(false));
		userRepository.deleteAll();
	}

	@Test
	void newsletterSignUpSaysThatItIsOff() {
		given().port(port).contentType(ContentType.JSON).body(Map.of("email", "shopper@example.com"))
				.post("/api/newsletter/subscribe")
				.then().statusCode(503).body("error", containsString("isn't available"));
	}

	@Test
	void saysSoInsteadOfPromisingAnEmail() {
		given().port(port).contentType(ContentType.JSON).body(Map.of("email", "shopper@example.com"))
				.post("/api/auth/forgot-password")
				.then().statusCode(503).body("error", containsString("isn't available"));
	}
}
