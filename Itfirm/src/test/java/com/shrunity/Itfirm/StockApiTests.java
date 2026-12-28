package com.shrunity.Itfirm;

import com.shrunity.Itfirm.Repository.CartRepository;
import com.shrunity.Itfirm.Repository.OrderRepository;
import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.Repository.ProductStockRepository;
import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.entity.Role;
import com.shrunity.Itfirm.entity.User;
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

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class StockApiTests {

	@LocalServerPort
	private int port;

	@Autowired
	private ProductRepository productRepository;
	@Autowired
	private ProductStockRepository stockRepository;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private CartRepository cartRepository;
	@Autowired
	private OrderRepository orderRepository;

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
		orderRepository.deleteAll();
		cartRepository.deleteAll();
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

	private static Map<String, Object> stock(String size, String color, int quantity, Integer previous) {
		Map<String, Object> s = new HashMap<>(Map.of("size", size, "color", color, "quantity", quantity));
		s.put("previous", previous);
		return s;
	}

	/** Sizes S and M in Plum and Black. */
	private static Map<String, Object> product(List<Map<String, Object>> stock) {
		Map<String, Object> p = new HashMap<>(Map.of("name", "Velvet Dress", "category", "dresses", "price", 3000,
				"sizes", List.of("S", "M"), "image", "https://example.com/dress.jpg", "description", "Soft velvet.",
				"colors", List.of(Map.of("name", "Plum", "hex", "#7A2B5F"), Map.of("name", "Black", "hex", "#000000"))));
		p.put("stock", stock);
		return p;
	}

	private int create(List<Map<String, Object>> stock) {
		return as(admin).body(product(stock)).post("/api/products").then().statusCode(201).extract().path("id");
	}

	private Integer left(int id, String size, String color) {
		return given().get("/api/products/" + id).path("stock.find { it.size == '" + size + "' && it.color == '" + color + "' }.quantity");
	}

	private static Map<String, Object> line(int id, String size, String color, int quantity) {
		return Map.of("productId", id, "size", size, "color", color, "quantity", quantity);
	}

	private static Map<String, Object> orderOf(Object... lines) {
		return Map.of("items", List.of(lines), "paymentMethod", "COD",
				"shippingAddress", Map.of("fullName", "Test", "phone", "9876543210", "line1", "1 Main Road",
						"city", "Indore", "state", "MP", "pincode", "452001"));
	}

	private ValidatableResponse order(Object... lines) {
		return as(shopper).body(orderOf(lines)).post("/api/orders").then();
	}

	@Test
	void ordersTakeStockAndStopWhenItRunsOut() {
		int id = create(List.of(stock("S", "Plum", 3, null), stock("M", "Plum", 5, null)));
		assertEquals(0, left(id, "M", "Black")); // not mentioned: none in stock

		order(line(id, "S", "Plum", 2)).statusCode(201);
		assertEquals(1, left(id, "S", "Plum"));
		assertEquals(5, left(id, "M", "Plum"));

		// Nothing is taken when any part of the order fails
		order(line(id, "M", "Plum", 1), line(id, "S", "Plum", 2)).statusCode(400)
				.body("error", equalTo("There aren't enough of Velvet Dress (size S, Plum): only 1 left."));
		assertEquals(5, left(id, "M", "Plum"));
		// Splitting the quantity over two lines doesn't get around it
		order(line(id, "S", "Plum", 1), line(id, "S", "Plum", 1)).statusCode(400);

		order(line(id, "S", "Plum", 1)).statusCode(201);
		order(line(id, "S", "Plum", 1)).statusCode(400).body("error", containsString("sold out"));
		as(shopper).get("/api/orders").then().body("$", hasSize(2));
	}

	@Test
	void customersOrderingAtTheSameMomentCannotOversell() {
		int id = create(List.of(stock("S", "Plum", 3, null)));
		long placed = IntStream.range(0, 12).parallel()
				.map(i -> given().port(port).header("Authorization", "Bearer " + shopper).contentType(ContentType.JSON)
						.body(orderOf(line(id, "S", "Plum", 1))).post("/api/orders").statusCode())
				.filter(status -> status == 201).count();
		assertEquals(3, placed);
		assertEquals(0, left(id, "S", "Plum"));
	}

	@Test
	void cancellingReturnsStockUnlessTheOrderHasShipped() {
		int id = create(List.of(stock("S", "Plum", 5, null)));
		int byCustomer = order(line(id, "S", "Plum", 1)).extract().path("id");
		int byAdmin = order(line(id, "S", "Plum", 1)).extract().path("id");
		int shipped = order(line(id, "S", "Plum", 1)).extract().path("id");
		assertEquals(2, left(id, "S", "Plum"));

		as(shopper).post("/api/orders/" + byCustomer + "/cancel").then().statusCode(200);
		assertEquals(3, left(id, "S", "Plum"));
		as(admin).body(Map.of("status", "Cancelled")).put("/api/admin/orders/" + byAdmin + "/status").then().statusCode(200);
		assertEquals(4, left(id, "S", "Plum"));

		for (String status : List.of("Shipped", "Cancelled")) {
			as(admin).body(Map.of("status", status)).put("/api/admin/orders/" + shipped + "/status").then().statusCode(200);
		}
		assertEquals(4, left(id, "S", "Plum"));
	}

	@Test
	void untrackedProductsKeepSellingAndOldOrdersDoNotAddStock() {
		int id = create(null);
		given().get("/api/products/" + id).then().body("stock", nullValue());
		int before = order(line(id, "S", "Plum", 10)).statusCode(201).extract().path("id");

		as(admin).body(product(List.of(stock("S", "Plum", 2, null)))).put("/api/products/" + id).then().statusCode(200);
		as(shopper).post("/api/orders/" + before + "/cancel").then().statusCode(200);
		assertEquals(2, left(id, "S", "Plum"));
	}

	@Test
	void editingAProductDoesNotOverwriteStockSoldMeanwhile() {
		int id = create(List.of(stock("S", "Plum", 5, null), stock("M", "Plum", 5, null)));
		order(line(id, "S", "Plum", 2)).statusCode(201); // while the admin has the form open

		// S wasn't edited, so it keeps the 3 that are left; M was
		as(admin).body(product(List.of(stock("S", "Plum", 5, 5), stock("M", "Plum", 8, 5)))).put("/api/products/" + id)
				.then().statusCode(200);
		assertEquals(3, left(id, "S", "Plum"));
		assertEquals(8, left(id, "M", "Plum"));

		as(admin).body(product(List.of(stock("S", "Plum", 9, 5)))).put("/api/products/" + id)
				.then().statusCode(400).body("error", containsString("changed to 3 while you were editing"));
		as(admin).body(product(null)).put("/api/products/" + id).then().statusCode(200);
		assertEquals(3, left(id, "S", "Plum"));
	}

	@Test
	void stockFollowsSizesAndColoursAndIsDeletedWithTheProduct() {
		int id = create(List.of(stock("S", "Plum", 5, null)));
		Map<String, Object> changed = product(List.of(stock("L", "Plum", 7, null)));
		changed.put("sizes", List.of("S", "L"));
		changed.put("colors", List.of(Map.of("name", "plum", "hex", "#7A2B5F")));
		as(admin).body(changed).put("/api/products/" + id).then().statusCode(200)
				.body("stock.size", containsInAnyOrder("S", "L"))
				.body("stock.quantity", containsInAnyOrder(5, 7));

		as(admin).body(product(List.of(stock("XL", "Plum", 1, null)))).put("/api/products/" + id).then().statusCode(400);
		as(admin).body(product(List.of(stock("S", "Plum", -1, null)))).put("/api/products/" + id).then().statusCode(400);

		as(admin).delete("/api/products/" + id).then().statusCode(204);
		assertEquals(0, stockRepository.count());
	}

	@Test
	void savedCartSaysHowManyAreLeft() {
		int id = create(List.of(stock("S", "Plum", 2, null)));
		as(shopper).body(Map.of("items", List.of(line(id, "S", "Plum", 1), line(id, "M", "Plum", 1)))).put("/api/cart");
		as(shopper).get("/api/cart").then().body("items.available", contains(2, 0));
	}
}
