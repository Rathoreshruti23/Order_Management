package com.shrunity.Itfirm;

import com.shrunity.Itfirm.Repository.OrderRepository;
import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.Repository.ReviewRepository;
import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.Service.ReviewService;
import com.shrunity.Itfirm.entity.CustomerOrder;
import com.shrunity.Itfirm.entity.OrderItem;
import com.shrunity.Itfirm.entity.OrderStatus;
import com.shrunity.Itfirm.entity.Product;
import com.shrunity.Itfirm.entity.Role;
import com.shrunity.Itfirm.entity.ShippingAddress;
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
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ReviewApiTests {

	@LocalServerPort
	private int port;
	@Autowired
	private ProductRepository productRepository;
	@Autowired
	private ReviewRepository reviewRepository;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private OrderRepository orderRepository;
	@Autowired
	private ReviewService reviewService;
	@Autowired
	private TransactionTemplate transaction;

	private String asha;
	private String admin;
	private Long dress;

	@BeforeEach
	void setup() {
		RestAssured.port = port;
		asha = signUp("asha@example.com", "Asha Devi Rao");
		admin = signUp("admin@example.com", "Boss");
		User user = userRepository.findByEmail("admin@example.com").orElseThrow();
		user.setRole(Role.ROLE_ADMIN);
		userRepository.save(user);
		dress = product("Velvet Dress");
	}

	@AfterEach
	void cleanUp() {
		orderRepository.deleteAll();
		productRepository.deleteAll();
		userRepository.deleteAll();
		assertEquals(0, reviewRepository.count()); // gone with their product
	}

	private Long product(String name) {
		Product p = new Product();
		p.setProductName(name);
		p.setCategory("dresses");
		p.setPrice(3000);
		p.setMfd("N/A");
		p.setExp("N/A");
		return productRepository.save(p).getId();
	}

	private String signUp(String email, String name) {
		Map<String, String> account = Map.of("fullName", name, "email", email, "password", "secret123");
		given().contentType(ContentType.JSON).body(account).post("/api/auth/register").then().statusCode(200);
		return given().contentType(ContentType.JSON).body(account).post("/api/auth/login").path("token");
	}

	private void order(String email, Long productId, String status) {
		CustomerOrder order = new CustomerOrder();
		order.setUser(userRepository.findByEmail(email).orElseThrow());
		order.setStatus(status);
		order.setPaymentMethod("COD");
		order.setShippingAddress(new ShippingAddress("Test", "9876543210", "1 Main Road", "Indore", "MP", "452001"));
		order.getItems().add(new OrderItem(productId, "Velvet Dress", null, "S", "Plum", 1, 3000, null, null));
		orderRepository.save(order);
	}

	private RequestSpecification as(String token) {
		return given().header("Authorization", "Bearer " + token).contentType(ContentType.JSON);
	}

	private ValidatableResponse review(String token, Object body) {
		return as(token).body(body).put("/api/products/" + dress + "/reviews/mine").then();
	}

	private ValidatableResponse shown() {
		return given().get("/api/products/" + dress + "/reviews").then().statusCode(200);
	}

	private void expectScore(float rating, int count) {
		given().get("/api/products/" + dress).then().body("rating", equalTo(rating)).body("reviewCount", equalTo(count));
	}

	@Test
	void onlyCustomersWhoReceivedItCanReview() {
		Map<String, Object> stars = Map.of("rating", 5);
		given().contentType(ContentType.JSON).body(stars).put("/api/products/" + dress + "/reviews/mine").then().statusCode(401);
		given().get("/api/products/" + dress + "/reviews/mine").then().statusCode(401);
		review(asha, stars).statusCode(400).body("error", containsString("delivered"));

		order("asha@example.com", dress, OrderStatus.SHIPPED);
		order("asha@example.com", product("Other"), OrderStatus.DELIVERED);
		order("admin@example.com", dress, OrderStatus.DELIVERED);
		review(asha, stars).statusCode(400);
		as(asha).get("/api/products/" + dress + "/reviews/mine").then().statusCode(200).body("allowed", equalTo(false));

		order("asha@example.com", dress, OrderStatus.DELIVERED);
		as(asha).get("/api/products/" + dress + "/reviews/mine").then().body("allowed", equalTo(true)).body("review", nullValue());
		review(asha, stars).statusCode(200).body("review.rating", equalTo(5)).body("review.text", nullValue());
		as(asha).body(stars).put("/api/products/999999/reviews/mine").then().statusCode(404);
	}

	@Test
	void ratingFollowsTheReviews() {
		order("asha@example.com", dress, OrderStatus.DELIVERED);
		order("admin@example.com", dress, OrderStatus.DELIVERED);
		expectScore(0, 0);
		review(asha, Map.of("rating", 5, "text", "  Lovely 💜 \n")).statusCode(200)
				.body("rating", equalTo(5f)).body("reviewCount", equalTo(1));
		review(admin, Map.of("rating", 4)).body("rating", equalTo(4.5f)).body("reviewCount", equalTo(2));
		review(asha, Map.of("rating", 2, "text", "It shrank")).body("rating", equalTo(3f)).body("reviewCount", equalTo(2));
		expectScore(3, 2);

		shown().body("totalElements", equalTo(2)).body("content.name", contains("Boss", "Asha R."))
				.body("content.text", contains(null, "It shrank")).body("content.customerEmail", everyItem(nullValue()));
		given().get("/api/reviews/latest").then().statusCode(200).body("text", contains("It shrank"))
				.body("[0].productName", equalTo("Velvet Dress"));

		as(asha).delete("/api/products/" + dress + "/reviews/mine").then().statusCode(200)
				.body("review", nullValue()).body("rating", equalTo(4f)).body("reviewCount", equalTo(1));
		as(admin).delete("/api/products/" + dress + "/reviews/mine").then().statusCode(200);
		expectScore(0, 0);
	}

	@Test
	void refusesOtherRatings() {
		order("asha@example.com", dress, OrderStatus.DELIVERED);
		review(asha, Map.of("rating", 0)).statusCode(400);
		review(asha, Map.of("rating", 6)).statusCode(400);
		review(asha, Map.of("text", "Nice")).statusCode(400);
		review(asha, Map.of("rating", 5, "text", "x".repeat(1001))).statusCode(400);
		expectScore(0, 0);
	}

	@Test
	void adminsCanHideReviews() {
		order("asha@example.com", dress, OrderStatus.DELIVERED);
		int id = review(asha, Map.of("rating", 1, "text", "Buy at spam.example")).extract().path("review.id");
		String path = "/api/admin/products/" + dress + "/reviews/" + id;
		as(asha).get("/api/admin/reviews").then().statusCode(403);
		as(asha).body(Map.of("hidden", true)).put(path).then().statusCode(403);

		as(admin).body(Map.of("hidden", true)).put(path).then().statusCode(200).body("hidden", equalTo(true));
		shown().body("content", empty());
		given().get("/api/reviews/latest").then().body("$", empty());
		expectScore(0, 0);
		as(admin).get("/api/admin/reviews?hidden=true").then().body("content.customerEmail", contains("asha@example.com"));
		as(admin).get("/api/admin/reviews?hidden=false").then().body("content", empty());

		// Its author still sees it, but can't bring it back
		as(asha).get("/api/products/" + dress + "/reviews/mine").then().body("review.hidden", equalTo(true));
		review(asha, Map.of("rating", 5)).statusCode(400);
		as(asha).delete("/api/products/" + dress + "/reviews/mine").then().statusCode(400);

		as(admin).body(Map.of("hidden", false)).put(path).then().statusCode(200);
		expectScore(1, 1);
		as(asha).delete("/api/products/" + dress + "/reviews/mine").then().statusCode(200);
		as(admin).body(Map.of("hidden", true)).put(path).then().statusCode(400).body("error", containsString("deleted"));
	}

	@Test
	void reviewsAtTheSameMomentAllCount() throws Exception {
		List<String> tokens = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			tokens.add(signUp("c" + i + "@example.com", "C"));
			order("c" + i + "@example.com", dress, OrderStatus.DELIVERED);
		}
		var pool = Executors.newFixedThreadPool(8);
		try {
			List<Future<Integer>> answers = new ArrayList<>();
			for (int i = 0; i < 8; i++) { // each customer twice
				String token = tokens.get(i % 4);
				answers.add(pool.submit(() -> review(token, Map.of("rating", 4)).extract().statusCode()));
			}
			for (Future<Integer> answer : answers) {
				assertEquals(200, answer.get());
			}
		} finally {
			pool.shutdown();
		}
		expectScore(4, 4);
	}

	@Test
	void changingAProductKeepsARatingSavedMeanwhile() {
		order("asha@example.com", dress, OrderStatus.DELIVERED);
		transaction.executeWithoutResult(t -> {
			Product p = productRepository.findById(dress).orElseThrow();
			review(asha, Map.of("rating", 5)).statusCode(200);
			p.setPrice(2500);
		});
		given().get("/api/products/" + dress).then().body("price", equalTo(2500));
		expectScore(5, 1);
	}

	@Test
	void clearsRatingsThatNoReviewExplains() {
		order("asha@example.com", dress, OrderStatus.DELIVERED);
		review(asha, Map.of("rating", 5)).statusCode(200);
		Long invented = product("Old demo product");
		Product p = productRepository.findById(invented).orElseThrow();
		p.setRating(4.7);
		p.setReviewCount(186);
		productRepository.save(p);
		reviewService.clearUnexplainedRatings();
		given().get("/api/products/" + invented).then().body("reviewCount", equalTo(0)).body("rating", equalTo(0f));
		expectScore(5, 1);
	}
}
