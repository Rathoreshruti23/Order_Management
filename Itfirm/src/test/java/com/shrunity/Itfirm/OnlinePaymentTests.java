package com.shrunity.Itfirm;

import com.shrunity.Itfirm.Repository.*;
import com.shrunity.Itfirm.Service.PaymentJob;
import com.shrunity.Itfirm.entity.CustomerOrder;
import com.shrunity.Itfirm.entity.Role;
import com.shrunity.Itfirm.entity.User;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class OnlinePaymentTests {

	private static final FakeRazorpay RAZORPAY = new FakeRazorpay();
	private static final int PAISE = 249900;

	@DynamicPropertySource
	static void razorpay(DynamicPropertyRegistry settings) {
		settings.add("app.razorpay.key-id", () -> "rzp_test_key");
		settings.add("app.razorpay.key-secret", () -> "rzp-secret");
		settings.add("app.razorpay.url", RAZORPAY::url);
	}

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
	private PaymentJob job;
	@MockitoBean
	private JavaMailSender mailSender;

	private String shopper;
	private String admin;
	private int product;

	@BeforeEach
	void setup() {
		RAZORPAY.reset();
		RestAssured.port = port;
		shopper = signUp("shopper@example.com");
		admin = signUp("admin@example.com");
		verify(mailSender, timeout(5000).times(2)).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));
		clearInvocations(mailSender);
		User customer = userRepository.findByEmail("shopper@example.com").orElseThrow();
		customer.setEmailConfirmed(true);
		userRepository.save(customer);
		User boss = userRepository.findByEmail("admin@example.com").orElseThrow();
		boss.setRole(Role.ROLE_ADMIN);
		userRepository.save(boss);
		product = as(admin).body(Map.of("name", "Wrap Dress", "category", "dresses", "price", 2499,
				"sizes", List.of("M"), "colors", List.of(Map.of("name", "Red", "hex", "#AA0000")),
				"image", "https://example.com/dress.jpg", "description", "Soft.",
				"stock", List.of(Map.of("size", "M", "color", "Red", "quantity", 1))))
				.post("/api/products").then().statusCode(201).extract().path("id");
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

	private int order() {
		return as(shopper).body(Map.of("items", List.of(Map.of("productId", product, "size", "M", "color", "Red", "quantity", 1)),
				"paymentMethod", "ONLINE", "shippingAddress", Map.of("fullName", "Asha Rao", "phone", "9876543210",
						"line1", "1 Main Road", "city", "Indore", "state", "MP", "pincode", "452001"))).post("/api/orders")
				.then().statusCode(201).body("status", equalTo("Awaiting payment")).body("payBefore", notNullValue())
				.extract().path("id");
	}

	private ValidatableResponse call(int order, String action) {
		return as(shopper).post("/api/orders/" + order + "/" + action).then();
	}

	private String start(int order) {
		return call(order, "pay").statusCode(200).body("checkout.keyId", equalTo("rzp_test_key"))
				.body("checkout.amount", equalTo(PAISE)).extract().path("checkout.razorpayOrderId");
	}

	private int stock() {
		return given().get("/api/products/" + product).path("stock[0].quantity");
	}

	/** Moves the order into the past and runs the regular check. */
	private void checkAfter(int order, Duration age) {
		CustomerOrder o = orderRepository.findById((long) order).orElseThrow();
		Instant past = Instant.now().minus(age);
		o.setCreatedAt(past);
		o.setPaymentCheckAt(past);
		orderRepository.save(o);
		job.run();
	}

	private void assertOrder(String status, String paymentStatus) {
		as(shopper).get("/api/orders").then().body("[0].status", equalTo(status)).body("[0].paymentStatus", equalTo(paymentStatus));
	}

	private SimpleMailMessage email(int sentSoFar) {
		ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender, timeout(5000).times(sentSoFar)).send(sent.capture());
		return sent.getValue();
	}

	@Test
	void payingPlacesTheOrderAndEmailsOnlyThen() {
		as(shopper).get("/api/orders/payment-methods").then().body("$", equalTo(List.of("COD", "ONLINE")));
		int id = order();
		assertEquals(0, stock());
		String razorpayOrder = start(id);
		assertEquals(PAISE, RAZORPAY.orders.get(razorpayOrder).get("amount"));
		assertEquals(razorpayOrder, start(id)); // trying again pays the same Razorpay order
		RAZORPAY.pay(razorpayOrder, "failed", PAISE);
		call(id, "check-payment").statusCode(200).body("status", equalTo("Awaiting payment"));
		verify(mailSender, after(300).never()).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));

		RAZORPAY.pay(razorpayOrder, "captured", PAISE);
		call(id, "check-payment").statusCode(200).body("status", equalTo("Placed"))
				.body("paymentStatus", equalTo("Paid")).body("payBefore", nullValue());
		assertTrue(email(1).getText().contains("(paid online)"));
		call(id, "pay").statusCode(200).body("checkout", nullValue());
	}

	@Test
	void heldPaymentIsTaken() {
		int id = order();
		String razorpayOrder = start(id);
		String held = RAZORPAY.pay(razorpayOrder, "authorized", PAISE);
		call(id, "check-payment").body("status", equalTo("Placed"));
		assertEquals("captured", RAZORPAY.payments.get(held).get("status"));
	}

	@Test
	void paymentIsFoundWhenTheBrowserWasClosed() {
		int id = order();
		RAZORPAY.pay(start(id), "captured", PAISE);
		checkAfter(id, Duration.ofMinutes(40));
		assertOrder("Placed", "Paid");
		assertEquals(0, stock());
	}

	@Test
	void unpaidOrderIsCancelledAndItemsReturn() {
		int id = order();
		start(id);
		checkAfter(id, Duration.ofMinutes(20));
		assertOrder("Awaiting payment", "Unpaid");
		checkAfter(id, Duration.ofMinutes(33));
		assertOrder("Cancelled", "Unpaid");
		assertEquals(1, stock());
		verify(mailSender, after(300).never()).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));
	}

	@Test
	void latePaymentIsRefunded() {
		int id = order();
		String razorpayOrder = start(id);
		call(id, "cancel").statusCode(200).body("status", equalTo("Cancelled"));
		assertEquals(1, stock());
		String payment = RAZORPAY.pay(razorpayOrder, "captured", PAISE);
		checkAfter(id, Duration.ofMinutes(5));
		assertOrder("Cancelled", "Refund due");
		assertTrue(email(1).getSubject().contains("refunding"));
		job.run();
		assertOrder("Cancelled", "Refunded");
		assertEquals(List.of(payment + ":" + PAISE), RAZORPAY.refunds);
		assertEquals(1, stock()); // not put back twice
	}

	@Test
	void cancellingAPaidOrderRefundsOnceEvenIfRazorpayIsDown() {
		int id = order();
		String payment = RAZORPAY.pay(start(id), "captured", PAISE);
		call(id, "check-payment").body("status", equalTo("Placed"));
		as(admin).body(Map.of("status", "Cancelled")).put("/api/admin/orders/" + id + "/status")
				.then().statusCode(200).body("paymentStatus", equalTo("Refund due"));
		assertTrue(email(2).getText().contains("We'll refund your payment"));
		RAZORPAY.down = true;
		job.run();
		assertOrder("Cancelled", "Refund due");
		RAZORPAY.down = false;
		job.run(); // waits 10 minutes first
		assertTrue(RAZORPAY.refunds.isEmpty());
		checkAfter(id, Duration.ofHours(1));
		assertOrder("Cancelled", "Refunded");
		job.run();
		assertEquals(List.of(payment + ":" + PAISE), RAZORPAY.refunds);
	}

	private int deliver(String method, int quantity) {
		as(admin).body(Map.of("name", "Wrap Dress", "category", "dresses", "price", 2499,
				"sizes", List.of("M"), "colors", List.of(Map.of("name", "Red", "hex", "#AA0000")),
				"image", "https://example.com/dress.jpg", "description", "Soft.",
				"stock", List.of(Map.of("size", "M", "color", "Red", "quantity", 5, "previous", 1))))
				.put("/api/products/" + product).then().statusCode(200);
		int id = as(shopper).body(Map.of("items", List.of(Map.of("productId", product, "size", "M", "color", "Red", "quantity", quantity)),
				"paymentMethod", method, "shippingAddress", Map.of("fullName", "Asha Rao", "phone", "9876543210",
						"line1", "1 Main Road", "city", "Indore", "state", "MP", "pincode", "452001"))).post("/api/orders")
				.then().statusCode(201).extract().path("id");
		if (method.equals("ONLINE")) {
			String razorpayOrder = call(id, "pay").extract().path("checkout.razorpayOrderId");
			RAZORPAY.pay(razorpayOrder, "captured", PAISE * quantity);
			call(id, "check-payment").body("status", equalTo("Placed"));
		}
		askReturn(id, 1, "asha@okbank").statusCode(400); // not delivered yet
		for (String status : List.of("Shipped", "Delivered")) {
			as(admin).body(Map.of("status", status)).put("/api/admin/orders/" + id + "/status").then().statusCode(200);
		}
		as(shopper).get("/api/orders").then().body("[0].returnBefore", notNullValue());
		return id;
	}

	private ValidatableResponse askReturn(int id, int quantity, String upiId) {
		return as(shopper).body(Map.of("items", List.of(Map.of("line", 0, "quantity", quantity)),
				"reason", "Doesn't fit", "details", " Too long ", "upiId", upiId)).post("/api/orders/" + id + "/return").then();
	}

	private ValidatableResponse setReturn(int id, String status, String note, boolean restock) {
		return as(admin).body(Map.of("status", status, "note", note, "restock", restock))
				.put("/api/admin/orders/" + id + "/return").then();
	}

	private ValidatableResponse markSent(int id, String upiId) {
		return as(admin).body(Map.of("status", "Refunded", "upiId", upiId)).put("/api/admin/orders/" + id + "/return").then();
	}

	private void changeOrder(int id, java.util.function.Consumer<CustomerOrder> change) {
		CustomerOrder order = orderRepository.findById((long) id).orElseThrow();
		change.accept(order);
		orderRepository.save(order);
	}

	@Test
	void anEarlierRefundIsNotTakenOffTheReturn() {
		int id = deliver("ONLINE", 2);
		RAZORPAY.payments.get("pay_1").put("amount_refunded", 50000); // the shop said sorry for a late delivery
		askReturn(id, 1, "").statusCode(200);
		setReturn(id, "Approved", "", false).statusCode(200);
		setReturn(id, "Refund due", "", false).statusCode(200);
		job.run();
		job.run();
		assertEquals(List.of("pay_1:" + PAISE), RAZORPAY.refunds);
		as(shopper).get("/api/orders").then().body("[0].orderReturn.status", equalTo("Refunded"));
	}

	@Test
	void refundRazorpayRefusesCanBeClosedByHand() {
		int id = deliver("ONLINE", 1);
		askReturn(id, 1, "").statusCode(200);
		setReturn(id, "Approved", "", false).statusCode(200);
		setReturn(id, "Refund due", "", false).statusCode(200);
		RAZORPAY.down = true;
		job.run();
		markSent(id, "").statusCode(400); // give Razorpay time first
		changeOrder(id, o -> org.springframework.test.util.ReflectionTestUtils.setField(o.getOrderReturn(), "receivedAt",
				Instant.now().minus(Duration.ofHours(2))));
		markSent(id, "").statusCode(200).body("orderReturn.status", equalTo("Refunded"));
		as(shopper).get("/api/orders").then().body("[0].orderReturn.refundedByHand", equalTo(true));
		assertTrue(email(5).getText().contains("We've sent \u20B92,499 for the items"));
		RAZORPAY.down = false;
		changeOrder(id, o -> assertNull(o.getPaymentCheckAt()));
		job.run();
		assertTrue(RAZORPAY.refunds.isEmpty());
	}

	@Test
	void upiIdCanBeCorrectedUntilTheRefundIsSent() {
		int id = deliver("COD", 1);
		askReturn(id, 1, "ahsa@okbank").statusCode(200);
		setReturn(id, "Approved", "", false).statusCode(200);
		setReturn(id, "Refund due", "", false).statusCode(200);
		as(admin).body(Map.of("upiId", "boss@okbank")).put("/api/orders/" + id + "/return/upi").then().statusCode(404);
		as(shopper).body(Map.of("upiId", "nonsense")).put("/api/orders/" + id + "/return/upi").then().statusCode(400);
		as(shopper).body(Map.of("upiId", "asha@okbank")).put("/api/orders/" + id + "/return/upi")
				.then().statusCode(200).body("orderReturn.upiId", equalTo("asha@okbank"));
		// The admin's page still shows the old one
		markSent(id, "ahsa@okbank").statusCode(400).body("error", containsString("asha@okbank"));
		markSent(id, "asha@okbank").statusCode(200);
		as(shopper).body(Map.of("upiId", "late@okbank")).put("/api/orders/" + id + "/return/upi").then().statusCode(400);
	}

	@Test
	void returnsStayOpenAllOfTheLastDay() {
		int id = deliver("COD", 1);
		java.time.ZonedDateTime today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"))
				.atStartOfDay(java.time.ZoneId.of("Asia/Kolkata"));
		changeOrder(id, o -> o.setDeliveredAt(today.minusDays(7).toInstant()));
		as(shopper).get("/api/orders").then().body("[0].returnBefore", notNullValue());
		changeOrder(id, o -> o.setDeliveredAt(today.minusDays(7).minusMinutes(1).toInstant()));
		as(shopper).get("/api/orders").then().body("[0].returnBefore", nullValue());
		changeOrder(id, o -> o.setDeliveredAt(today.minusDays(7).toInstant()));
		askReturn(id, 1, "a.b@bank").statusCode(200);
	}

	@Test
	void returningPartOfAnOnlineOrderRefundsThatPart() {
		int id = deliver("ONLINE", 3);
		assertEquals(2, stock());
		askReturn(id, 4, "").statusCode(400);
		askReturn(id, 2, "").statusCode(200).body("orderReturn.status", equalTo("Requested"))
				.body("orderReturn.refund", equalTo(4998)).body("orderReturn.details", equalTo("Too long"))
				.body("items[0].returnQuantity", equalTo(2)).body("returnBefore", nullValue());
		askReturn(id, 1, "").statusCode(400).body("error", containsString("already"));
		as(admin).get("/api/admin/orders/returns").then().statusCode(200).body("totalElements", equalTo(1));
		setReturn(id, "Refund due", "", true).statusCode(400); // not approved yet
		setReturn(id, "Approved", "", false).statusCode(200);
		assertTrue(email(3).getText().contains("- 2 x Wrap Dress, size M, Red"));
		job.run();
		assertTrue(RAZORPAY.refunds.isEmpty());
		setReturn(id, "Refund due", "", true).statusCode(200).body("orderReturn.nextStatuses", empty());
		assertEquals(4, stock());
		assertTrue(email(4).getText().contains("We'll refund \u20B94,998 to the way you paid"));
		job.run();
		job.run();
		assertEquals(List.of("pay_1:499800"), RAZORPAY.refunds);
		as(shopper).get("/api/orders").then().body("[0].status", equalTo("Delivered"))
				.body("[0].orderReturn.status", equalTo("Refunded"));
		as(admin).get("/api/admin/orders/returns").then().body("totalElements", equalTo(0));
	}

	@Test
	void returnRefundIsSentOnceEvenIfRazorpayIsDown() {
		int id = deliver("ONLINE", 1);
		askReturn(id, 1, "").statusCode(200);
		setReturn(id, "Approved", "", false).statusCode(200);
		setReturn(id, "Refund due", "", false).statusCode(200);
		assertEquals(4, stock()); // damaged, so not for sale again
		job.run(); // notes that nothing was refunded before
		RAZORPAY.down = true;
		job.run();
		as(shopper).get("/api/orders").then().body("[0].orderReturn.status", equalTo("Refund due"));
		RAZORPAY.down = false;
		RAZORPAY.payments.get("pay_1").put("amount_refunded", PAISE); // it had worked after all
		CustomerOrder order = orderRepository.findById((long) id).orElseThrow();
		order.setPaymentCheckAt(Instant.now().minusSeconds(1));
		orderRepository.save(order);
		job.run();
		as(shopper).get("/api/orders").then().body("[0].orderReturn.status", equalTo("Refunded"));
		assertTrue(RAZORPAY.refunds.isEmpty());
	}

	@Test
	void cashOrderIsRefundedByUpiByAnAdmin() {
		int id = deliver("COD", 1);
		askReturn(id, 1, "not a upi id").statusCode(400).body("error", containsString("UPI ID"));
		askReturn(id, 1, " asha.rao@okbank ").statusCode(200).body("orderReturn.upiId", equalTo("asha.rao@okbank"));
		setReturn(id, "Approved", "", false).statusCode(200);
		setReturn(id, "Refund due", "", true).statusCode(200).body("orderReturn.nextStatuses", equalTo(List.of("Refunded")));
		job.run();
		markSent(id, "asha.rao@okbank").statusCode(200);
		assertTrue(email(5).getText().contains("We've sent \u20B92,499 to asha.rao@okbank"));
		assertTrue(RAZORPAY.refunds.isEmpty());
		assertEquals(5, stock());
	}

	@Test
	void returnsCanBeDeclinedAndRunOutAndAreForOwnOrdersOnly() {
		int id = deliver("COD", 1);
		as(admin).body(Map.of("items", List.of(Map.of("line", 0, "quantity", 1)), "reason", "Doesn't fit", "upiId", "a.b@bank"))
				.post("/api/orders/" + id + "/return").then().statusCode(404);
		as(shopper).body(Map.of("status", "Approved")).put("/api/admin/orders/" + id + "/return").then().statusCode(403);
		setReturn(id, "Approved", "", false).statusCode(400);
		for (Object items : List.of(List.of(), List.of(Map.of("line", 1, "quantity", 1)), List.of(Map.of("line", 0, "quantity", 0)),
				List.of(Map.of("line", 0, "quantity", 1), Map.of("line", 0, "quantity", 1)))) {
			as(shopper).body(Map.of("items", items, "reason", "Doesn't fit", "upiId", "a.b@bank"))
					.post("/api/orders/" + id + "/return").then().statusCode(400);
		}
		CustomerOrder order = orderRepository.findById((long) id).orElseThrow();
		order.setDeliveredAt(Instant.now().minus(Duration.ofDays(8)));
		orderRepository.save(order);
		askReturn(id, 1, "a.b@bank").statusCode(400).body("error", containsString("7 days"));
		order = orderRepository.findById((long) id).orElseThrow();
		order.setDeliveredAt(Instant.now().minus(Duration.ofDays(6)));
		orderRepository.save(order);
		askReturn(id, 1, "a.b@bank").statusCode(200);
		setReturn(id, "Declined", " ", false).statusCode(400);
		setReturn(id, "Declined", "It has been worn.", false).statusCode(200);
		assertTrue(email(3).getText().contains("It has been worn."));
		as(shopper).get("/api/orders").then().body("[0].orderReturn.note", equalTo("It has been worn."));
		assertEquals(4, stock());
	}

	@Test
	void refundAlreadyMadeInRazorpayIsNotRepeated() {
		int id = order();
		String payment = RAZORPAY.pay(start(id), "captured", PAISE);
		call(id, "check-payment").body("status", equalTo("Placed"));
		call(id, "cancel").statusCode(200);
		RAZORPAY.payments.get(payment).put("amount_refunded", PAISE);
		job.run();
		assertOrder("Cancelled", "Refunded");
		assertTrue(RAZORPAY.refunds.isEmpty());
	}

	@Test
	void paymentWithAFeeOnTopCounts() {
		int id = order();
		String payment = RAZORPAY.pay(start(id), "captured", PAISE + 5900);
		call(id, "check-payment").body("status", equalTo("Placed")).body("paymentStatus", equalTo("Paid"));
		call(id, "cancel").statusCode(200);
		job.run();
		assertEquals(List.of(payment + ":" + (PAISE + 5900)), RAZORPAY.refunds);
	}

	@Test
	void paymentOfTooLittleIsReturned() {
		int id = order();
		String payment = RAZORPAY.pay(start(id), "captured", 100);
		call(id, "check-payment").body("status", equalTo("Cancelled")).body("paymentStatus", equalTo("Refund due"));
		assertEquals(1, stock());
		job.run();
		assertOrder("Cancelled", "Refunded");
		assertEquals(List.of(payment + ":100"), RAZORPAY.refunds);
	}

	@Test
	void itemsReturnEvenIfRazorpayNeverAnswers() {
		int id = order();
		String razorpayOrder = start(id);
		RAZORPAY.down = true;
		checkAfter(id, Duration.ofMinutes(40)); // it may be back soon, and the order may be paid
		assertOrder("Awaiting payment", "Unpaid");
		checkAfter(id, Duration.ofHours(3));
		assertOrder("Cancelled", "Unpaid");
		assertEquals(1, stock());
		// Paid after all: found once Razorpay is back
		RAZORPAY.down = false;
		RAZORPAY.pay(razorpayOrder, "captured", PAISE);
		checkAfter(id, Duration.ofHours(4));
		assertOrder("Cancelled", "Refund due");
		assertEquals(1, stock());
	}

	@Test
	void slowRazorpayDoesNotStopTheShop() throws Exception {
		as(admin).body(Map.of("name", "Wrap Dress", "category", "dresses", "price", 2499,
				"sizes", List.of("M"), "colors", List.of(Map.of("name", "Red", "hex", "#AA0000")),
				"image", "https://example.com/dress.jpg", "description", "Soft.",
				"stock", List.of(Map.of("size", "M", "color", "Red", "quantity", 15, "previous", 1))))
				.put("/api/products/" + product).then().statusCode(200);
		List<Integer> orders = IntStream.range(0, 15).mapToObj(i -> order()).toList();
		RAZORPAY.delayMillis = 4000;
		ExecutorService customers = Executors.newFixedThreadPool(15);
		try {
			List<Future<Integer>> paying = orders.stream()
					.map(id -> customers.submit(() -> as(shopper).post("/api/orders/" + id + "/pay").statusCode())).toList();
			Thread.sleep(1000);
			long before = System.nanoTime();
			given().get("/api/products").then().statusCode(200);
			long millis = Duration.ofNanos(System.nanoTime() - before).toMillis();
			assertTrue(millis < 1500, "The product page took " + millis + " ms");
			List<Integer> answers = new java.util.ArrayList<>();
			for (Future<Integer> answer : paying) {
				answers.add(answer.get());
			}
			assertTrue(answers.contains(200) && answers.contains(503), answers.toString());
		} finally {
			customers.shutdownNow();
		}
	}

	@Test
	void razorpayDownKeepsTheOrder() {
		int id = order();
		RAZORPAY.down = true;
		call(id, "pay").statusCode(503).body("error", containsString("payment service"));
		RAZORPAY.down = false;
		start(id);
	}

	@Test
	void othersCantPayAndAdminsCantShipUnpaid() {
		int id = order();
		as(admin).post("/api/orders/" + id + "/pay").then().statusCode(404);
		as(admin).post("/api/orders/" + id + "/check-payment").then().statusCode(404);
		given().post("/api/orders/" + id + "/pay").then().statusCode(401);
		as(admin).body(Map.of("status", "Shipped")).put("/api/admin/orders/" + id + "/status").then().statusCode(400);
	}
}
