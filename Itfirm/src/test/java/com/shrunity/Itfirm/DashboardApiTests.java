package com.shrunity.Itfirm;

import com.shrunity.Itfirm.Repository.OrderRepository;
import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.Repository.ProductStockRepository;
import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.entity.CustomerOrder;
import com.shrunity.Itfirm.entity.OrderItem;
import com.shrunity.Itfirm.entity.OrderReturn;
import com.shrunity.Itfirm.entity.OrderStatus;
import com.shrunity.Itfirm.entity.Product;
import com.shrunity.Itfirm.entity.ProductStock;
import com.shrunity.Itfirm.entity.Role;
import com.shrunity.Itfirm.entity.User;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class DashboardApiTests {

	private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

	@LocalServerPort
	private int port;
	@Autowired
	private ProductRepository productRepository;
	@Autowired
	private ProductStockRepository stockRepository;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private OrderRepository orderRepository;

	private String admin;
	private User boss;

	@BeforeEach
	void setup() {
		RestAssured.port = port;
		admin = signUp("boss@example.com");
		boss = userRepository.findByEmail("boss@example.com").orElseThrow();
		boss.setRole(Role.ROLE_ADMIN);
		boss = userRepository.save(boss);
	}

	@AfterEach
	void cleanUp() {
		orderRepository.deleteAll();
		productRepository.deleteAll();
		userRepository.deleteAll();
	}

	private String signUp(String email) {
		Map<String, String> account = Map.of("fullName", "Test", "email", email, "password", "secret123");
		given().contentType(ContentType.JSON).body(account).post("/api/auth/register").then().statusCode(200);
		return given().contentType(ContentType.JSON).body(account).post("/api/auth/login").path("token");
	}

	private Product product(String name, String category) {
		Product p = new Product();
		p.setProductName(name);
		p.setCategory(category);
		p.setPrice(100);
		p.setMfd("N/A");
		p.setExp("N/A");
		return productRepository.save(p);
	}

	private static OrderItem item(long productId, String name, int quantity, Integer returned) {
		return new OrderItem(productId, name, null, "M", "Rose", quantity, 100, null, returned);
	}

	private void order(Instant at, String status, int total, String returnStatus, OrderItem... items) {
		CustomerOrder o = new CustomerOrder();
		o.setUser(boss);
		o.setCreatedAt(at);
		o.setStatus(status);
		o.setPaymentMethod("COD");
		o.setTotal(total);
		o.getItems().addAll(List.of(items));
		if (returnStatus != null) {
			OrderReturn r = new OrderReturn();
			r.setStatus(returnStatus);
			r.setReceivedAt(at.plusSeconds(1));
			r.setRefund(100);
			o.setOrderReturn(r);
		}
		orderRepository.save(o);
	}

	private void returned(Instant orderedAt, Instant receivedAt, String status, int refund) {
		CustomerOrder o = new CustomerOrder();
		o.setUser(boss);
		o.setCreatedAt(orderedAt);
		o.setStatus(OrderStatus.DELIVERED);
		o.setPaymentMethod("COD");
		o.setTotal(5000);
		OrderReturn r = new OrderReturn();
		r.setStatus(status);
		r.setRequestedAt(orderedAt.plus(Duration.ofDays(1)));
		r.setReceivedAt(receivedAt);
		r.setRefund(refund);
		o.setOrderReturn(r);
		orderRepository.save(o);
	}

	@Test
	void countsRefundsByTheDayTheItemsCameBack() {
		Instant now = Instant.now().minusSeconds(1);
		Instant start = LocalDate.now(INDIA).minusDays(6).atStartOfDay(INDIA).toInstant();
		Instant longAgo = now.minus(Duration.ofDays(20));
		returned(longAgo, now, OrderReturn.REFUND_DUE, 1);
		returned(longAgo, start, OrderReturn.REFUNDED, 20);
		returned(longAgo, start.minusSeconds(1), OrderReturn.REFUNDED, 300);
		returned(start, null, OrderReturn.APPROVED, 4000);
		returned(start, null, OrderReturn.REFUNDED, 50000); // from before receivedAt was recorded: goes by the request

		dashboard(7).body("refunds", equalTo(50021)).body("sales", equalTo(10000));
		dashboard(30).body("refunds", equalTo(50321));
	}

	private ValidatableResponse dashboard(int days) {
		return given().header("Authorization", "Bearer " + admin).get("/api/admin/dashboard?days=" + days).then().statusCode(200);
	}

	@Test
	void onlyForAdmins() {
		given().get("/api/admin/dashboard").then().statusCode(401);
		given().header("Authorization", "Bearer " + signUp("asha@example.com")).get("/api/admin/dashboard").then().statusCode(403);
		dashboard(-5).body("days", hasSize(1));
		dashboard(100000).body("days", hasSize(366));
	}

	@Test
	void worksForANewShop() {
		dashboard(30).body("sales", equalTo(0)).body("orders", equalTo(0)).body("refunds", equalTo(0)).body("days", hasSize(30))
				.body("bestSellers", empty()).body("lowStock", empty()).body("toShip", equalTo(0));
	}

	@Test
	void countsWhatWasSoldByIndianDays() {
		long id = product("New name", "dresses").getId();
		Instant now = Instant.now().minusSeconds(1);
		LocalDate today = LocalDate.now(INDIA);
		Instant sixDaysAgo = today.minusDays(6).atStartOfDay(INDIA).toInstant();
		order(now, OrderStatus.PLACED, 500, null, item(id, "Old name", 2, null));
		order(now, OrderStatus.CANCELLED, 9000, null, item(id, "Old name", 9, null));
		order(now, OrderStatus.AWAITING_PAYMENT, 9000, null, item(id, "Old name", 9, null));
		order(sixDaysAgo, OrderStatus.DELIVERED, 300, OrderReturn.REFUNDED, item(id, "Old name", 3, 1), item(777, "Deleted", 3, null));
		order(sixDaysAgo.plusSeconds(60), OrderStatus.DELIVERED, 200, OrderReturn.REQUESTED, item(id, "Old name", 1, 1));
		order(sixDaysAgo.minus(Duration.ofDays(7)), OrderStatus.SHIPPED, 60, null, item(888, "Earlier", 50, null));
		order(sixDaysAgo.minus(Duration.ofDays(7)).minusSeconds(1), OrderStatus.SHIPPED, 7000, null, item(888, "Earlier", 50, null));

		dashboard(7).body("sales", equalTo(1000)).body("orders", equalTo(3)).body("refunds", equalTo(100))
				.body("days", hasSize(7))
				.body("days[0].date", equalTo(today.minusDays(6).toString())).body("days[0].sales", equalTo(500)).body("days[0].orders", equalTo(2))
				.body("days[1].sales", equalTo(0))
				.body("days[6].date", equalTo(today.toString())).body("days[6].sales", equalTo(500))
				.body("previousSales", equalTo(60)).body("previousOrders", equalTo(1))
				.body("bestSellers.name", contains("New name", "Deleted")).body("bestSellers.pieces", contains(5, 3))
				.body("bestSellers.inStore", contains(true, false))
				.body("toShip", equalTo(1)).body("returnsToHandle", equalTo(1));
	}

	@Test
	void showsWhatIsRunningLow() {
		Product dress = product("Dress", "dresses");
		Product top = product("Top", "tops");
		Product full = product("Full", "tops");
		Product hidden = product("Not in the store", null);
		stockRepository.saveAll(List.of(new ProductStock(dress, "S", "Rose", 5), new ProductStock(dress, "M", "Rose", 1),
				new ProductStock(dress, "L", "Rose", 6), new ProductStock(top, "M", "Rose", 0),
				new ProductStock(full, "M", "Rose", 6), new ProductStock(hidden, "M", "Rose", 0)));
		dashboard(7).body("lowStockProducts", equalTo(2)).body("lowStock.name", contains("Top", "Dress"))
				.body("lowStock.soldOut", contains(1, 0)).body("lowStock.low", contains(0, 2));
	}
}
