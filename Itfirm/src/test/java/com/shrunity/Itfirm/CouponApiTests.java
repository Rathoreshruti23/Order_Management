package com.shrunity.Itfirm;

import com.shrunity.Itfirm.Repository.CartRepository;
import com.shrunity.Itfirm.Repository.CouponRepository;
import com.shrunity.Itfirm.Repository.OrderRepository;
import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.entity.Coupon;
import com.shrunity.Itfirm.entity.CustomerOrder;
import com.shrunity.Itfirm.entity.OrderStatus;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class CouponApiTests {

	@LocalServerPort
	private int port;
	@Autowired
	private ProductRepository productRepository;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private OrderRepository orderRepository;
	@Autowired
	private CartRepository cartRepository;
	@Autowired
	private CouponRepository couponRepository;
	@Autowired
	private TransactionTemplate transaction;

	private String admin;
	private String asha;
	private long dress; // 1999
	private long scarf; // 333

	@BeforeEach
	void setup() {
		RestAssured.port = port;
		asha = signUp("asha@example.com");
		admin = signUp("boss@example.com");
		User boss = userRepository.findByEmail("boss@example.com").orElseThrow();
		boss.setRole(Role.ROLE_ADMIN);
		userRepository.save(boss);
		dress = product("Dress", 1999);
		scarf = product("Scarf", 333);
	}

	@AfterEach
	void cleanUp() {
		couponRepository.deleteAll();
		orderRepository.deleteAll();
		cartRepository.deleteAll();
		productRepository.deleteAll();
		userRepository.deleteAll();
	}

	private long product(String name, int price) {
		Product p = new Product();
		p.setProductName(name);
		p.setCategory("dresses");
		p.setPrice(price);
		p.setMfd("N/A");
		p.setExp("N/A");
		return productRepository.save(p).getId();
	}

	private String signUp(String email) {
		Map<String, String> account = Map.of("fullName", "Test", "email", email, "password", "secret123");
		given().contentType(ContentType.JSON).body(account).post("/api/auth/register").then().statusCode(200);
		return given().contentType(ContentType.JSON).body(account).post("/api/auth/login").path("token");
	}

	private RequestSpecification as(String token) {
		return given().header("Authorization", "Bearer " + token).contentType(ContentType.JSON);
	}

	private static Map<String, Object> line(long product, int quantity) {
		return Map.of("productId", product, "size", "M", "color", "Rose", "quantity", quantity);
	}

	private ValidatableResponse create(Map<String, Object> coupon) {
		return as(admin).body(coupon).post("/api/admin/coupons").then();
	}

	private ValidatableResponse check(String token, String code, Object... lines) {
		return as(token).body(Map.of("code", code, "items", List.of(lines))).post("/api/coupons/check").then();
	}

	private ValidatableResponse order(String token, String code, Object... lines) {
		Map<String, Object> body = new HashMap<>(Map.of("items", List.of(lines), "paymentMethod", "COD",
				"shippingAddress", Map.of("fullName", "Test", "phone", "98765 43210", "line1", "1 Main Road",
						"city", "Indore", "state", "MP", "pincode", "452001")));
		body.put("couponCode", code);
		return as(token).body(body).post("/api/orders").then();
	}

	@Test
	void percentageWithAMostAndAMinimum() {
		create(Map.of("code", " welcome10 ", "percent", 10, "maxDiscount", 300, "minOrder", 1000)).statusCode(201)
				.body("code", equalTo("WELCOME10")).body("uses", equalTo(0)).body("deletable", equalTo(true));

		check(asha, "welcome10", line(scarf, 2)).statusCode(400)
				.body("error", equalTo("This coupon is for orders of \u20B91,000 or more. Add \u20B9334 to use it."));
		check(asha, "Welcome10 ", line(dress, 1)).statusCode(200).body("discount", equalTo(199)).body("code", equalTo("WELCOME10"));
		check(asha, "WELCOME10", line(dress, 2)).body("discount", equalTo(300));

		// Shipping still goes by the price before the discount
		order(asha, "welcome10", line(dress, 1)).statusCode(201).body("couponCode", equalTo("WELCOME10"))
				.body("discount", equalTo(199)).body("shippingFee", equalTo(0)).body("total", equalTo(1800));
		as(admin).get("/api/admin/orders").then().body("content[0].couponCode", equalTo("WELCOME10")).body("content[0].discount", equalTo(199));
		order(asha, "", line(scarf, 1)).statusCode(201).body("couponCode", nullValue()).body("discount", equalTo(0)).body("total", equalTo(432));
	}

	@Test
	void worksOncePerCustomerUnlessTheOrderIsCancelled() {
		create(Map.of("code", "FLAT200", "amount", 200, "minOrder", 500)).statusCode(201);
		int id = order(asha, "FLAT200", line(dress, 1)).statusCode(201).body("total", equalTo(1799)).extract().path("id");
		check(asha, "FLAT200", line(dress, 1)).statusCode(400).body("error", startsWith("You've already used this coupon."));
		order(asha, "flat200", line(dress, 1)).statusCode(400);
		assertEquals(1, orderRepository.count());

		as(asha).post("/api/orders/" + id + "/cancel").then().statusCode(200);
		as(admin).get("/api/admin/coupons").then().body("[0].uses", equalTo(0)).body("[0].deletable", equalTo(false));
		order(asha, "FLAT200", line(dress, 1)).statusCode(201);
		as(admin).get("/api/admin/coupons").then().body("[0].uses", equalTo(1));
	}

	@Test
	void ordersAtTheSameMomentKeepToTheLimit() throws Exception {
		create(Map.of("code", "FIRST3", "percent", 50, "maxUses", 3)).statusCode(201);
		List<String> shoppers = IntStream.range(0, 8).mapToObj(i -> signUp("s" + i + "@example.com")).toList();
		var pool = Executors.newFixedThreadPool(8);
		try {
			var answers = shoppers.stream()
					.map(s -> pool.submit(() -> order(s, "FIRST3", line(dress, 1)).extract().statusCode())).toList();
			int placed = 0;
			for (var answer : answers) {
				placed += answer.get() == 201 ? 1 : 0;
			}
			assertEquals(3, placed);
		} finally {
			pool.shutdown();
		}
		check(asha, "FIRST3", line(dress, 1)).statusCode(400).body("error", equalTo("This coupon has been used up."));
	}

	@Test
	void returnsRefundWhatWasPaid() {
		create(Map.of("code", "TEN", "percent", 10)).statusCode(201);
		int part = delivered("TEN", line(dress, 1), line(scarf, 3)); // 2998 - 299
		as(asha).body(returning(1, 1)).post("/api/orders/" + part + "/return").then().statusCode(200)
				.body("orderReturn.refund", equalTo(300)); // 333, less 33 of the discount
		as(asha).body(Map.of()).post("/api/orders/" + part + "/cancel").then().statusCode(400);

		create(Map.of("code", "HUNDRED", "amount", 100, "minOrder", 300)).statusCode(201);
		int all = delivered("HUNDRED", line(scarf, 1)); // 333 - 100 + 99 shipping
		as(asha).body(returning(0, 1)).post("/api/orders/" + all + "/return").then().statusCode(200)
				.body("orderReturn.refund", equalTo(233));
	}

	private int delivered(String code, Object... lines) {
		int id = order(asha, code, lines).statusCode(201).extract().path("id");
		transaction.executeWithoutResult(t -> {
			CustomerOrder o = orderRepository.findById((long) id).orElseThrow();
			o.setStatus(OrderStatus.DELIVERED);
			o.setDeliveredAt(Instant.now());
		});
		return id;
	}

	private static Map<String, Object> returning(int line, int quantity) {
		return Map.of("items", List.of(Map.of("line", line, "quantity", quantity)), "reason", "Doesn't fit", "upiId", "asha@bank");
	}

	@Test
	void refusesCodesThatDontWork() {
		int id = create(Map.of("code", "TEN", "percent", 10, "lastDay", LocalDate.now(Coupon.INDIA).toString()))
				.statusCode(201).extract().path("id");
		check(asha, "TEN", line(dress, 1)).statusCode(200);
		check(asha, "NOPE", line(dress, 1)).statusCode(400).body("error", equalTo("That coupon code isn't valid."));
		order(asha, "NOPE", line(dress, 1)).statusCode(400);

		as(admin).body(Map.of("active", false)).put("/api/admin/coupons/" + id).then().statusCode(204);
		check(asha, "TEN", line(dress, 1)).statusCode(400).body("error", equalTo("That coupon code isn't valid."));
		as(admin).body(Map.of("active", true)).put("/api/admin/coupons/" + id).then().statusCode(204);

		Coupon c = couponRepository.findByCode("TEN").orElseThrow();
		c.setLastDay(LocalDate.now(Coupon.INDIA).minusDays(1));
		couponRepository.save(c);
		check(asha, "TEN", line(dress, 1)).statusCode(400).body("error", equalTo("This coupon has expired."));
		assertEquals(0, orderRepository.count());
	}

	@Test
	void adminsManageThem() {
		given().contentType(ContentType.JSON).body("{}").post("/api/coupons/check").then().statusCode(401);
		as(asha).get("/api/admin/coupons").then().statusCode(403);
		as(asha).body(Map.of("code", "FREE", "percent", 90)).post("/api/admin/coupons").then().statusCode(403);

		for (Map<String, Object> bad : List.<Map<String, Object>>of(Map.of(), Map.of("code", "A B C", "percent", 10),
				Map.of("code", "TEN"), Map.of("code", "TEN", "percent", 10, "amount", 10, "minOrder", 100),
				Map.of("code", "TEN", "percent", 91), Map.of("code", "TEN", "percent", 0),
				Map.of("code", "TEN", "amount", 100), Map.of("code", "TEN", "amount", 100, "minOrder", 100),
				Map.of("code", "TEN", "percent", 10, "maxUses", 0), Map.of("code", "TEN", "percent", 10, "minOrder", -1),
				Map.of("code", "TEN", "percent", 10, "lastDay", "2020-01-01"))) {
			create(bad).statusCode(400).body("error", notNullValue());
		}
		int id = create(Map.of("code", "TEN", "percent", 10)).statusCode(201).extract().path("id");
		create(Map.of("code", "ten", "percent", 20)).statusCode(400).body("error", containsString("already"));
		as(admin).delete("/api/admin/coupons/" + id).then().statusCode(204);
		as(admin).delete("/api/admin/coupons/" + id).then().statusCode(400);

		int used = create(Map.of("code", "TEN", "percent", 20)).statusCode(201).extract().path("id");
		order(asha, "TEN", line(dress, 1)).statusCode(201);
		as(admin).delete("/api/admin/coupons/" + used).then().statusCode(400).body("error", containsString("Switch it off"));
	}
}
