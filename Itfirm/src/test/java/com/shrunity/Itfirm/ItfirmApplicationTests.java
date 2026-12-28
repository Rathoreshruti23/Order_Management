package com.shrunity.Itfirm;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasSize;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ItfirmApplicationTests {

	@LocalServerPort
	private int port;

	@BeforeEach
	void setup() {
		RestAssured.port = port;
	}

	@Test
	void testGetProducts() {
		Map<String, String> credentials = Map.of("email", "user@example.com", "password", "secret123");

		given().contentType(ContentType.JSON).body(credentials)
				.when().post("/api/auth/register")
				.then().statusCode(200);

		String token = given().contentType(ContentType.JSON).body(credentials)
				.when().post("/api/auth/login")
				.then().statusCode(200)
				.extract().path("token");

		given().header("Authorization", "Bearer " + token)
				.when().get("/api/product")
				.then()
				.statusCode(200)
				.body("content", hasSize(0));
	}

	@Test
	void testGetProductsWithoutTokenIsUnauthorized() {
		given()
				.when().get("/api/product")
				.then()
				.statusCode(401);
	}
}
