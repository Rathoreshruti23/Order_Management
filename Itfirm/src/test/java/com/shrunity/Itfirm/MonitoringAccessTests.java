package com.shrunity.Itfirm;

import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.entity.Role;
import com.shrunity.Itfirm.entity.User;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;

/** The monitoring pages, set up as in dev and prod, are for admins only. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"management.endpoints.web.exposure.include=*", "management.endpoints.web.base-path=/shrunity"})
@ActiveProfiles("test")
class MonitoringAccessTests {

	private static final List<String> PAGES = List.of("/shrunity", "/shrunity/", "/shrunity/health", "/shrunity/env",
			"/shrunity/env/java.version", "/shrunity/loggers", "/shrunity/custominfo");

	@LocalServerPort
	private int port;
	@Autowired
	private UserRepository userRepository;

	@AfterEach
	void cleanUp() {
		userRepository.deleteAll();
	}

	private RequestSpecification signedIn(String email, Role role) {
		Map<String, String> account = Map.of("fullName", "Test", "email", email, "password", "secret123");
		given().port(port).contentType(ContentType.JSON).body(account).post("/api/auth/register").then().statusCode(200);
		User user = userRepository.findByEmail(email).orElseThrow();
		user.setRole(role);
		userRepository.save(user);
		String token = given().port(port).contentType(ContentType.JSON).body(account).post("/api/auth/login").path("token");
		return given().port(port).header("Authorization", "Bearer " + token).contentType(ContentType.JSON);
	}

	@Test
	void customersAndVisitorsAreRefused() {
		for (String page : PAGES) {
			given().port(port).get(page).then().statusCode(401);
		}
		RequestSpecification customer = signedIn("shopper@example.com", Role.ROLE_USER);
		for (String page : PAGES) {
			given().spec(customer).get(page).then().statusCode(403);
		}
		given().spec(customer).body(Map.of("configuredLevel", "DEBUG")).post("/shrunity/loggers/com.shrunity")
				.then().statusCode(403);
	}

	@Test
	void adminsAreAllowed() {
		RequestSpecification admin = signedIn("admin@example.com", Role.ROLE_ADMIN);
		for (String page : List.of("/shrunity", "/shrunity/health", "/shrunity/env", "/shrunity/custominfo")) {
			given().spec(admin).get(page).then().statusCode(200);
		}
	}
}
