package com.shrunity.Itfirm;

import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;

/** Without a mail server, as in prod before one is set up. An empty setting counts as none. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "spring.mail.host=")
@ActiveProfiles("test")
class PasswordResetOffTests {

	@LocalServerPort
	private int port;

	@Test
	void saysSoInsteadOfPromisingAnEmail() {
		given().port(port).contentType(ContentType.JSON).body(Map.of("email", "shopper@example.com"))
				.post("/api/auth/forgot-password")
				.then().statusCode(503).body("error", containsString("isn't available"));
	}
}
