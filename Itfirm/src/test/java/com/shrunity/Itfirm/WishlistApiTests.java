package com.shrunity.Itfirm;

import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.Repository.WishlistRepository;
import com.shrunity.Itfirm.entity.Product;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class WishlistApiTests {

	@LocalServerPort
	private int port;
	@Autowired
	private ProductRepository productRepository;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private WishlistRepository wishlistRepository;

	private String asha;

	@BeforeEach
	void setup() {
		RestAssured.port = port;
		asha = signUp("asha@example.com");
	}

	@AfterEach
	void cleanUp() {
		productRepository.deleteAll();
		userRepository.deleteAll();
		assertEquals(0, wishlistRepository.count());
	}

	private int product(String category) {
		Product p = new Product();
		p.setProductName("Dress");
		p.setCategory(category);
		p.setPrice(3000);
		p.setMfd("N/A");
		p.setExp("N/A");
		return productRepository.save(p).getId().intValue();
	}

	private String signUp(String email) {
		Map<String, String> account = Map.of("fullName", "Test", "email", email, "password", "secret123");
		given().contentType(ContentType.JSON).body(account).post("/api/auth/register").then().statusCode(200);
		return given().contentType(ContentType.JSON).body(account).post("/api/auth/login").path("token");
	}

	private RequestSpecification as(String token) {
		return given().header("Authorization", "Bearer " + token).contentType(ContentType.JSON);
	}

	private ValidatableResponse add(Object... ids) {
		return as(asha).body(Map.of("productIds", List.of(ids))).post("/api/wishlist").then();
	}

	private ValidatableResponse saved(String token) {
		return as(token).get("/api/wishlist").then().statusCode(200);
	}

	@Test
	void savesAndRemovesProducts() {
		given().get("/api/wishlist").then().statusCode(401);
		int a = product("dresses");
		int b = product("tops");
		int c = product("jeans");
		saved(asha).body("$", empty());
		add(b).statusCode(200).body("$", contains(b));
		add(a, b, a, c).statusCode(200).body("$", contains(b, a, c)); // a guest's list, when they sign in

		String other = signUp("other@example.com");
		saved(other).body("$", empty());
		as(other).delete("/api/wishlist/" + a).then().statusCode(204);
		saved(asha).body("$", contains(b, a, c));

		as(asha).delete("/api/wishlist/" + a).then().statusCode(204);
		as(asha).delete("/api/wishlist/" + a).then().statusCode(204);
		saved(asha).body("$", contains(b, c));

		productRepository.deleteById((long) b);
		saved(asha).body("$", contains(c));
	}

	@Test
	void skipsWhatIsNotInTheStore() {
		int sold = product("dresses");
		add(product(null), 999999, sold).statusCode(200).body("$", contains(sold));
		add().statusCode(200).body("$", contains(sold));
		as(asha).body(Map.of()).post("/api/wishlist").then().statusCode(400);
		as(asha).body(Map.of("productIds", IntStream.range(0, 501).boxed().toList())).post("/api/wishlist").then().statusCode(400);
	}

	@Test
	void savingTheSameProductAtTheSameMomentWorks() throws Exception {
		int id = product("dresses");
		var pool = Executors.newFixedThreadPool(8);
		try {
			List<Future<Integer>> answers = IntStream.range(0, 8)
					.mapToObj(i -> pool.submit(() -> add(id).extract().statusCode())).toList();
			for (Future<Integer> answer : answers) {
				assertEquals(200, answer.get());
			}
		} finally {
			pool.shutdown();
		}
		saved(asha).body("$", contains(id));
	}
}
