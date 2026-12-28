package com.shrunity.Itfirm;

import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.entity.Role;
import com.shrunity.Itfirm.entity.User;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AdminProductApiTests {

	@LocalServerPort
	private int port;

	@Autowired
	private ProductRepository productRepository;
	@Autowired
	private UserRepository userRepository;

	private String admin;
	private String shopper;

	@BeforeEach
	void setup() {
		RestAssured.port = port;
		shopper = signUp("shopper@example.com");
		admin = signUp("admin@example.com");
		User user = userRepository.findByEmail("admin@example.com").orElseThrow();
		user.setRole(Role.ROLE_ADMIN);
		userRepository.save(user);
	}

	@AfterEach
	void cleanUp() {
		productRepository.deleteAll();
		userRepository.deleteAll();
	}

	private String signUp(String email) {
		Map<String, String> account = Map.of("fullName", "Test", "email", email, "password", "secret123");
		given().contentType(ContentType.JSON).body(account).post("/api/auth/register").then().statusCode(200);
		return given().contentType(ContentType.JSON).body(account).post("/api/auth/login").path("token");
	}

	private RequestSpecification as(String token) {
		return given().header("Authorization", "Bearer " + token).contentType(ContentType.JSON);
	}

	private static Map<String, Object> product() {
		Map<String, Object> p = new HashMap<>();
		p.put("name", " Velvet Dress ");
		p.put("category", "dresses");
		p.put("price", 3000);
		p.put("salePrice", 2000);
		p.put("sizes", List.of("S", "M"));
		p.put("colors", List.of(Map.of("name", "Plum", "hex", "#7A2B5F")));
		p.put("image", "https://example.com/dress.jpg");
		p.put("description", "Soft velvet.");
		p.put("tags", List.of("Party"));
		p.put("trending", true);
		p.put("isNew", true);
		return p;
	}

	private static Map<String, Object> with(String key, Object value) {
		Map<String, Object> p = product();
		p.put(key, value);
		return p;
	}

	@Test
	void adminAddsEditsAndDeletesAProduct() {
		int id = as(admin).body(product()).post("/api/products")
				.then().statusCode(201)
				.body("name", equalTo("Velvet Dress"))
				.body("rating", equalTo(0f))
				.extract().path("id");
		given().get("/api/products?q=party").then().body("id", contains(id));
		given().get("/api/products?category=new-arrivals").then().body("id", contains(id));

		Map<String, Object> changed = with("name", "Velvet Gown");
		changed.put("salePrice", null);
		changed.put("tags", List.of());
		changed.put("isNew", false);
		as(admin).body(changed).put("/api/products/" + id).then().statusCode(200);
		given().get("/api/products/" + id).then()
				.body("name", equalTo("Velvet Gown"))
				.body("salePrice", equalTo(3000)) // no sale: the customer pays the full price
				.body("tags", hasSize(0))
				.body("isNew", equalTo(false));

		as(admin).delete("/api/products/" + id).then().statusCode(204);
		given().get("/api/products/" + id).then().statusCode(404);
		as(admin).delete("/api/products/" + id).then().statusCode(404);
		as(admin).body(product()).put("/api/products/" + id).then().statusCode(404);
	}

	@Test
	void otherUsersCannotChangeProducts() {
		int id = as(admin).body(product()).post("/api/products").path("id");

		as(shopper).body(product()).post("/api/products").then().statusCode(403);
		as(shopper).body(product()).put("/api/products/" + id).then().statusCode(403);
		as(shopper).delete("/api/products/" + id).then().statusCode(403);
		given().contentType(ContentType.JSON).body(product()).post("/api/products").then().statusCode(401);
		given().delete("/api/products/" + id).then().statusCode(401);

		assertEquals(1, productRepository.count());
	}

	@Test
	void invalidProductsAreRejected() {
		as(admin).body(with("name", " ")).post("/api/products")
				.then().statusCode(400).body("name", equalTo("Enter a product name."));
		as(admin).body(with("salePrice", 3001)).post("/api/products")
				.then().statusCode(400).body("error", equalTo("The sale price can't be higher than the price."));
		as(admin).body(with("colors", List.of(Map.of("name", "Plum", "hex", "#000000"), Map.of("name", "plum", "hex", "#111111"))))
				.post("/api/products").then().statusCode(400).body("error", containsString("different name"));

		List<Map<String, Object>> invalid = Arrays.asList(
				with("category", "new-arrivals"), with("category", null), with("price", 0), with("price", 100001),
				with("price", null), with("salePrice", 0), with("sizes", List.of()), with("sizes", List.of("XXL")),
				with("colors", List.of()), with("colors", List.of(Map.of("name", "Red", "hex", "red"))),
				with("image", "javascript:alert(1)"), with("description", ""));
		for (Map<String, Object> body : invalid) {
			as(admin).body(body).post("/api/products").then().statusCode(400);
		}
		assertEquals(0, productRepository.count());
	}

	@Test
	void profileSaysWhoIsAnAdmin() {
		as(admin).get("/api/auth/me").then().body("admin", equalTo(true));
		as(shopper).get("/api/auth/me").then().body("admin", equalTo(false));
	}
}
