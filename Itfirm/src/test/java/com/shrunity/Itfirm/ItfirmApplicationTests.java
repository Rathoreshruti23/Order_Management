package com.shrunity.Itfirm;

import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.entity.Product;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ItfirmApplicationTests {

	@LocalServerPort
	private int port;

	@BeforeEach
	void setup() {
		RestAssured.port = port;
	}

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private ProductRepository productRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@AfterEach
	void cleanUp() {
		productRepository.deleteAll();
		userRepository.deleteAll();
	}

	private String login(Map<String, String> credentials) {
		return given().contentType(ContentType.JSON).body(credentials)
				.when().post("/api/auth/login")
				.then().statusCode(200)
				.extract().path("token");
	}

	private String userToken() {
		Map<String, String> credentials = Map.of("email", "user@example.com", "password", "secret123");
		given().contentType(ContentType.JSON).body(credentials)
				.when().post("/api/auth/register")
				.then().statusCode(200);
		return login(credentials);
	}

	private String adminToken() {
		User admin = new User();
		admin.setEmail("admin@example.com");
		admin.setPassword(passwordEncoder.encode("secret123"));
		admin.setRole(Role.ROLE_ADMIN);
		userRepository.save(admin);
		return login(Map.of("email", "admin@example.com", "password", "secret123"));
	}

	private RequestSpecification as(String token) {
		return given().header("Authorization", "Bearer " + token).contentType(ContentType.JSON);
	}

	private void saveProduct() {
		Product product = new Product();
		product.setProductName("Book");
		product.setPrice(230);
		product.setMfd("01/01/2026");
		product.setExp("01/01/2030");
		productRepository.save(product);
	}

	@Test
	void testGetProducts() {
		saveProduct();
		String token = userToken();

		// Every API version returns the real product name
		for (String path : List.of("/api/product", "/api/v1/product", "/api/v2/product")) {
			as(token).when().get(path)
					.then().statusCode(200)
					.body("content", hasSize(1))
					.body("content[0].productName", equalTo("Book"));
		}
	}

	@Test
	void testMissingProductIsNotFound() {
		String token = adminToken();

		as(token).when().get("/api/product/999")
				.then().statusCode(404)
				.body("error", equalTo("Product not found with ID: 999"));
		as(token).when().delete("/api/product/999")
				.then().statusCode(404);
		as(token).when().get("/no-such-page")
				.then().statusCode(404);
	}

	@Test
	void testInvalidPriceIsNotSaved() {
		as(adminToken()).body(Map.of("productName", "Book", "price", -5, "mfd", "a", "exp", "b"))
				.when().post("/api/product/create")
				.then().statusCode(400);

		assertEquals(0, productRepository.count());
	}

	@Test
	void testOnlyAdminCanChangeProducts() {
		saveProduct();
		String user = userToken();
		Long id = productRepository.findAll().get(0).getId();
		Map<String, Object> body = Map.of("productName", "Changed", "price", 1, "mfd", "a", "exp", "b");

		for (String path : List.of("/api/product", "/api/v1/product", "/api/v2/product")) {
			as(user).when().delete(path).then().statusCode(403);
			as(user).when().delete(path + "/" + id).then().statusCode(403);
			as(user).body(body).when().put(path + "/" + id).then().statusCode(403);
			as(user).body(body).when().post(path + "/create").then().statusCode(403);
		}
		assertEquals(1, productRepository.count());
		assertEquals("Book", productRepository.findAll().get(0).getProductName());

		as(adminToken()).when().delete("/api/product").then().statusCode(200);
		assertEquals(0, productRepository.count());
	}

	@Test
	void testGetProductsWithoutTokenIsUnauthorized() {
		given()
				.when().get("/api/product")
				.then()
				.statusCode(401);
	}
}
