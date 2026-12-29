package com.shrunity.Itfirm;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shrunity.Itfirm.Repository.CartRepository;
import com.shrunity.Itfirm.Repository.OrderRepository;
import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.entity.Product;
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
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.ActiveProfiles;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class CartAndOrderApiTests {

	@LocalServerPort
	private int port;

	@Autowired
	private ProductRepository productRepository;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private CartRepository cartRepository;
	@Autowired
	private OrderRepository orderRepository;
	@Autowired
	private ObjectMapper mapper;

	private Product dress;    // sale price 2499, sizes XS-L
	private Product earrings; // sale price 599, sizes S and M
	private String shopper;

	@BeforeEach
	void setup() throws Exception {
		RestAssured.port = port;
		List<Product> demo = productRepository.saveAll(mapper.readValue(
				new ClassPathResource("demo-products.json").getInputStream(), new TypeReference<List<Product>>() { }));
		dress = byName(demo, "Rosewater Wrap Dress");
		earrings = byName(demo, "Gold Hoop Earrings");
		shopper = signUp("shopper@example.com");
	}

	@AfterEach
	void cleanUp() {
		orderRepository.deleteAll();
		cartRepository.deleteAll();
		productRepository.deleteAll();
		userRepository.deleteAll();
	}

	private static Product byName(List<Product> products, String name) {
		return products.stream().filter(p -> p.getProductName().equals(name)).findFirst().orElseThrow();
	}

	private String signUp(String email) {
		Map<String, String> account = Map.of("fullName", "Test", "email", email, "password", "secret123");
		given().contentType(ContentType.JSON).body(account).post("/api/auth/register").then().statusCode(200);
		return given().contentType(ContentType.JSON).body(account).post("/api/auth/login").path("token");
	}

	private RequestSpecification as(String token) {
		return given().header("Authorization", "Bearer " + token).contentType(ContentType.JSON);
	}

	private static Map<String, Object> line(Product p, String size, String color, int quantity) {
		return Map.of("productId", p.getId(), "size", size, "color", color, "quantity", quantity);
	}

	private static Map<String, Object> order(Object... lines) {
		Map<String, Object> body = new HashMap<>();
		body.put("items", List.of(lines));
		body.put("shippingAddress", new HashMap<>(Map.of("fullName", "Test", "phone", "98765 43210", "line1", "1 Main Road",
				"city", "Indore", "state", "MP", "pincode", "452001")));
		body.put("paymentMethod", "COD");
		return body;
	}

	@Test
	void cartIsSavedPerUserAndReplacedOnSave() {
		as(shopper).get("/api/cart").then().statusCode(200).body("items", hasSize(0));

		as(shopper).body(Map.of("items", List.of(line(dress, "M", "Rose", 2), line(earrings, "S", "Gold", 1))))
				.put("/api/cart").then().statusCode(200);
		as(shopper).get("/api/cart").then()
				.body("items.name", contains("Rosewater Wrap Dress", "Gold Hoop Earrings"))
				.body("items[0].price", equalTo(2499))
				.body("items[0].mrp", equalTo(3499))
				.body("items[0].quantity", equalTo(2));

		as(signUp("other@example.com")).get("/api/cart").then().body("items", hasSize(0));

		as(shopper).body(Map.of("items", List.of(line(earrings, "S", "Gold", 3)))).put("/api/cart").then().statusCode(200);
		as(shopper).get("/api/cart").then().body("items.quantity", contains(3));
	}

	@Test
	void cartLeavesOutDeletedProductsAndRejectsBadQuantities() {
		as(shopper).body(Map.of("items", List.of(line(dress, "M", "Rose", 1), line(earrings, "S", "Gold", 1)))).put("/api/cart");
		productRepository.deleteById(dress.getId());
		as(shopper).get("/api/cart").then().body("items.name", contains("Gold Hoop Earrings"));

		for (int quantity : new int[]{0, -1, 11}) {
			as(shopper).body(Map.of("items", List.of(line(earrings, "S", "Gold", quantity)))).put("/api/cart")
					.then().statusCode(400);
		}
	}

	@Test
	void orderIsPricedByTheServerAndEmptiesTheCart() {
		as(shopper).body(Map.of("items", List.of(line(dress, "M", "Rose", 2)))).put("/api/cart");
		Map<String, Object> cheat = new HashMap<>(line(dress, "M", "Rose", 2));
		cheat.put("price", 1);

		as(shopper).body(order(cheat, line(earrings, "S", "Gold", 1))).post("/api/orders")
				.then().statusCode(201)
				.body("total", equalTo(2 * 2499 + 599))
				.body("shippingFee", equalTo(0))
				.body("status", equalTo("Placed"));

		as(shopper).get("/api/cart").then().body("items", hasSize(0));
		as(shopper).get("/api/orders").then()
				.body("$", hasSize(1))
				.body("[0].items.name", contains("Rosewater Wrap Dress", "Gold Hoop Earrings"))
				.body("[0].createdAt", notNullValue());
	}

	@Test
	void smallOrdersPayShipping() {
		as(shopper).body(order(line(earrings, "S", "Gold", 1))).post("/api/orders")
				.then().statusCode(201).body("shippingFee", equalTo(99)).body("total", equalTo(698));
	}

	@Test
	void pastOrdersKeepTheirPriceAndSurviveProductDeletion() {
		as(shopper).body(order(line(dress, "M", "Rose", 1))).post("/api/orders").then().statusCode(201);
		productRepository.deleteById(dress.getId());
		as(shopper).get("/api/orders").then()
				.body("[0].items[0].name", equalTo("Rosewater Wrap Dress"))
				.body("[0].total", equalTo(2499));
	}

	@Test
	void ordersAreNewestFirstAndPrivate() {
		as(shopper).body(order(line(dress, "M", "Rose", 1))).post("/api/orders").then().statusCode(201);
		as(shopper).body(order(line(earrings, "S", "Gold", 1))).post("/api/orders").then().statusCode(201);
		as(shopper).get("/api/orders").then().body("total", contains(698, 2499));

		as(signUp("other@example.com")).get("/api/orders").then().body("$", hasSize(0));
		given().get("/api/orders").then().statusCode(401);
		given().get("/api/cart").then().statusCode(401);
	}

	@Test
	void invalidOrdersAreRejected() {
		as(shopper).body(order(line(dress, "XL", "Rose", 1))).post("/api/orders")
				.then().statusCode(400).body("error", equalTo("Rosewater Wrap Dress isn't available in size XL."));
		as(shopper).body(order(line(dress, "M", "Neon", 1))).post("/api/orders").then().statusCode(400);
		as(shopper).body(order(line(dress, "M", "Rose", -3))).post("/api/orders").then().statusCode(400);
		as(shopper).body(order(line(dress, "M", "Rose", 11))).post("/api/orders").then().statusCode(400);
		as(shopper).body(order()).post("/api/orders").then().statusCode(400);

		Map<String, Object> missingProduct = order(Map.of("productId", 999999, "size", "M", "color", "Rose", "quantity", 1));
		as(shopper).body(missingProduct).post("/api/orders")
				.then().statusCode(400).body("error", containsString("no longer available"));

		Map<String, Object> badPayment = order(line(dress, "M", "Rose", 1));
		badPayment.put("paymentMethod", "FREE");
		as(shopper).body(badPayment).post("/api/orders").then().statusCode(400);
		// Razorpay isn't set up in this test
		badPayment.put("paymentMethod", "ONLINE");
		as(shopper).body(badPayment).post("/api/orders").then().statusCode(400).body("error", containsString("cash on delivery"));
		as(shopper).get("/api/orders/payment-methods").then().statusCode(200).body("$", equalTo(List.of("COD")));

		Map<String, Object> badAddress = order(line(dress, "M", "Rose", 1));
		badAddress.put("shippingAddress", Map.of("fullName", "Test", "phone", "123"));
		as(shopper).body(badAddress).post("/api/orders").then().statusCode(400);

		assertEquals(0, orderRepository.count());
	}

	private String admin() {
		String token = signUp("admin@example.com");
		User user = userRepository.findByEmail("admin@example.com").orElseThrow();
		user.setRole(Role.ROLE_ADMIN);
		userRepository.save(user);
		return token;
	}

	private int placeOrder(String token) {
		return as(token).body(order(line(dress, "M", "Rose", 1))).post("/api/orders").then().statusCode(201).extract().path("id");
	}

	private ValidatableResponse setStatus(String token, int id, String status) {
		return as(token).body(Map.of("status", status)).put("/api/admin/orders/" + id + "/status").then();
	}

	@Test
	void adminSeesEveryOrderInPagesAndByStatus() {
		int first = placeOrder(shopper);
		int second = placeOrder(signUp("other@example.com"));
		int third = placeOrder(shopper);
		String admin = admin();
		setStatus(admin, first, "Shipped").statusCode(200);

		as(admin).get("/api/admin/orders").then().statusCode(200)
				.body("content.id", contains(third, second, first))
				.body("content.customerEmail", contains("shopper@example.com", "other@example.com", "shopper@example.com"))
				.body("content[0].shippingAddress.city", equalTo("Indore"))
				.body("content[0].nextStatuses", contains("Shipped", "Cancelled"))
				.body("totalElements", equalTo(3));
		as(admin).get("/api/admin/orders?size=2&page=1").then()
				.body("content.id", contains(first)).body("page", equalTo(1)).body("totalPages", equalTo(2));
		as(admin).get("/api/admin/orders?status=Shipped").then().body("content.id", contains(first));
	}

	@Test
	void adminMovesAnOrderForwardOnly() {
		int id = placeOrder(shopper);
		String admin = admin();

		setStatus(admin, id, "Delivered").statusCode(400)
				.body("error", equalTo("An order with status Placed can't be changed to Delivered."));
		setStatus(admin, id, "Lost").statusCode(400);
		setStatus(admin, id, "").statusCode(400);
		setStatus(admin, id, "Shipped").statusCode(200).body("nextStatuses", contains("Delivered", "Cancelled"));
		as(shopper).get("/api/orders").then().body("[0].status", equalTo("Shipped")).body("[0].cancellable", equalTo(false));
		setStatus(admin, id, "Delivered").statusCode(200).body("nextStatuses", hasSize(0));
		setStatus(admin, id, "Placed").statusCode(400);
		setStatus(admin, 999999, "Shipped").statusCode(404);
	}

	@Test
	void onlyAdminsManageOrders() {
		int id = placeOrder(shopper);
		as(shopper).get("/api/admin/orders").then().statusCode(403);
		setStatus(shopper, id, "Shipped").statusCode(403);
		given().get("/api/admin/orders").then().statusCode(401);
		as(shopper).get("/api/orders").then().body("[0].status", equalTo("Placed"));
	}

	@Test
	void customersCancelTheirOwnOrderUntilItShips() {
		int cancelled = placeOrder(shopper);
		int shipped = placeOrder(shopper);
		String admin = admin();
		setStatus(admin, shipped, "Shipped").statusCode(200);

		as(signUp("other@example.com")).post("/api/orders/" + cancelled + "/cancel").then().statusCode(404);
		as(shopper).post("/api/orders/" + cancelled + "/cancel").then().statusCode(200).body("status", equalTo("Cancelled"));
		as(shopper).post("/api/orders/" + cancelled + "/cancel").then().statusCode(400);
		as(shopper).post("/api/orders/" + shipped + "/cancel").then().statusCode(400)
				.body("error", equalTo("This order can't be cancelled any more. Its status is Shipped."));
		setStatus(admin, cancelled, "Shipped").statusCode(400);
	}
}
