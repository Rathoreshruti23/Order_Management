package com.shrunity.Itfirm;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.entity.Product;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

/** The parts of the API the React storefront relies on. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class StorefrontApiTests {

	private static final Map<String, String> ACCOUNT =
			Map.of("fullName", "Test User", "email", "shopper@example.com", "password", "secret123");

	@LocalServerPort
	private int port;

	@Autowired
	private ProductRepository productRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private ObjectMapper mapper;

	@BeforeEach
	void setup() throws Exception {
		RestAssured.port = port;
		List<Product> demo = mapper.readValue(
				new ClassPathResource("demo-products.json").getInputStream(), new TypeReference<>() { });
		productRepository.saveAll(demo);

		Product notInStore = new Product();
		notInStore.setProductName("Stock item");
		notInStore.setPrice(10);
		notInStore.setMfd("a");
		notInStore.setExp("b");
		productRepository.save(notInStore);
	}

	@AfterEach
	void cleanUp() {
		productRepository.deleteAll();
		userRepository.deleteAll();
	}

	private String signUpAndLogin() {
		given().contentType(ContentType.JSON).body(ACCOUNT).post("/api/auth/register").then().statusCode(200);
		return given().contentType(ContentType.JSON).body(ACCOUNT).post("/api/auth/login")
				.then().statusCode(200)
				.body("user.fullName", equalTo("Test User"))
				.body("user.email", equalTo("shopper@example.com"))
				.body("user", not(hasKey("password")))
				.extract().path("token");
	}

	@Test
	void catalogueIsPublicAndHasTheStorefrontShape() {
		given().get("/api/products").then().statusCode(200)
				.body("$", hasSize(19))
				.body("name", not(hasItem("Stock item")))
				.body("[0].name", equalTo("Rosewater Wrap Dress"))
				.body("[0].price", equalTo(3499))
				.body("[0].salePrice", equalTo(2499))
				.body("[0].sizes", contains("XS", "S", "M", "L"))
				.body("[0].colors[0].hex", equalTo("#E4829A"))
				.body("[0].tags", hasItem("party"))
				.body("[0].isNew", equalTo(true));
	}

	@Test
	void catalogueFilters() {
		given().get("/api/products?category=dresses").then().body("category", everyItem(equalTo("dresses"))).body("$", hasSize(4));
		given().get("/api/products?category=new-arrivals").then().body("isNew", everyItem(equalTo(true))).body("$", not(empty()));
		given().get("/api/products?trending=true&limit=3").then().body("trending", everyItem(equalTo(true))).body("$", hasSize(3));
		given().get("/api/products?maxPrice=1000&sort=price-asc").then().body("salePrice", contains(599, 699, 999));
		given().get("/api/products?sort=price-desc&limit=1").then().body("[0].salePrice", equalTo(6499));
		given().get("/api/products?sort=rating&limit=1").then().body("[0].rating", equalTo(4.9f));
		given().get("/api/products?q=KURTA").then().body("name", hasItem("Chanderi Silk Kurta Set"));
		given().get("/api/products?q=wedding&category=accessories").then().body("$", hasSize(3)); // matches tags
		given().queryParam("q", "%").get("/api/products").then().body("$", hasSize(0));
	}

	@Test
	void productDetails() {
		int id = given().get("/api/products?limit=1").path("[0].id");
		given().get("/api/products/" + id).then().statusCode(200).body("name", equalTo("Rosewater Wrap Dress"));
		given().get("/api/products/999999").then().statusCode(404).body("error", equalTo("We couldn't find that product."));
	}

	@Test
	void profileNeedsAValidToken() {
		String token = signUpAndLogin();
		given().header("Authorization", "Bearer " + token).get("/api/auth/me")
				.then().statusCode(200).body("fullName", equalTo("Test User"));
		given().get("/api/auth/me").then().statusCode(401);

		// A token whose account is gone is treated as signed out, not as a server error
		userRepository.deleteAll();
		given().header("Authorization", "Bearer " + token).get("/api/auth/me").then().statusCode(401);
		given().header("Authorization", "Bearer " + token).get("/api/products").then().statusCode(200);
	}

	@Test
	void duplicateEmailHasAReadableError() {
		signUpAndLogin();
		given().contentType(ContentType.JSON).body(ACCOUNT).post("/api/auth/register")
				.then().statusCode(400).body("error", equalTo("Email already in use"));
	}

	@Test
	void onlyTheStorefrontOriginPassesCors() {
		given().header("Origin", "http://localhost:5173")
				.header("Access-Control-Request-Method", "GET")
				.header("Access-Control-Request-Headers", "authorization,content-type")
				.options("/api/auth/me")
				.then().statusCode(200).header("Access-Control-Allow-Origin", "http://localhost:5173");
		given().header("Origin", "http://evil.example").get("/api/products").then().statusCode(403);
	}
}
