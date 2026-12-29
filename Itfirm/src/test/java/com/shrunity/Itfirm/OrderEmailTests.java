package com.shrunity.Itfirm;

import com.shrunity.Itfirm.Repository.CartRepository;
import com.shrunity.Itfirm.Repository.OrderRepository;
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
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class OrderEmailTests {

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
	@MockitoBean
	private JavaMailSender mailSender;

	private String shopper;
	private String admin;
	private int product;

	@BeforeEach
	void setup() {
		RestAssured.port = port;
		shopper = signUp("shopper@example.com");
		admin = signUp("admin@example.com");
		verify(mailSender, timeout(5000).times(2)).send(any(SimpleMailMessage.class)); // confirm your address
		clearInvocations(mailSender);
		User customer = userRepository.findByEmail("shopper@example.com").orElseThrow();
		customer.setEmailConfirmed(true);
		userRepository.save(customer);
		User user = userRepository.findByEmail("admin@example.com").orElseThrow();
		user.setRole(Role.ROLE_ADMIN);
		userRepository.save(user);
		product = as(admin).body(Map.of("name", "Silk Saree", "category", "ethnic-wear", "price", 60000,
				"sizes", List.of("M"), "colors", List.of(Map.of("name", "Red", "hex", "#AA0000")),
				"image", "https://example.com/saree.jpg", "description", "Silk.",
				"stock", List.of(Map.of("size", "M", "color", "Red", "quantity", 4))))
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

	private io.restassured.response.Response order(int quantity) {
		return as(shopper).body(Map.of("items", List.of(Map.of("productId", product, "size", "M", "color", "Red", "quantity", quantity)),
				"paymentMethod", "COD", "shippingAddress", Map.of("fullName", "Asha Rao", "phone", "9876543210",
						"line1", "1 Main Road", "city", "Indore", "state", "MP", "pincode", "452001"))).post("/api/orders");
	}

	private void setStatus(int id, String status, int expected) {
		as(admin).body(Map.of("status", status)).put("/api/admin/orders/" + id + "/status").then().statusCode(expected);
	}

	/** Waits for the number of emails sent so far and returns the latest. */
	private SimpleMailMessage email(int sentSoFar) {
		ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender, timeout(5000).times(sentSoFar)).send(sent.capture());
		assertArrayEquals(new String[]{"shopper@example.com"}, sent.getValue().getTo());
		return sent.getValue();
	}

	private static void assertSays(SimpleMailMessage email, String... texts) {
		for (String text : texts) {
			assertTrue(email.getText().contains(text), () -> "Missing \"" + text + "\" in:\n" + email.getText());
		}
	}

	@Test
	void customerHearsWhenAnOrderIsPlacedAndShippedButNotDelivered() {
		int id = order(2).then().statusCode(201).extract().path("id");
		SimpleMailMessage placed = email(1);
		assertEquals("We've got your order #" + id, placed.getSubject());
		assertSays(placed, "Hello Asha Rao,", "- 2 x Silk Saree, size M, Red: \u20B91,20,000", "Shipping: free",
				"Total: \u20B91,20,000 (cash on delivery)", "Indore, MP 452001", "http://localhost:5173/orders");

		setStatus(id, "Delivered", 400); // refused, so no email
		setStatus(id, "Shipped", 200);
		SimpleMailMessage shipped = email(2);
		assertEquals("Your order #" + id + " is on its way", shipped.getSubject());
		assertSays(shipped, "Please have \u20B91,20,000 ready");

		setStatus(id, "Delivered", 200);
		verify(mailSender, after(500).times(2)).send(any(SimpleMailMessage.class));
	}

	@Test
	void cancellationSaysWhoCancelled() {
		int first = order(1).path("id");
		email(1);
		as(shopper).post("/api/orders/" + first + "/cancel").then().statusCode(200);
		assertSays(email(2), "as you asked", "You don't need to pay anything");

		int second = order(1).path("id");
		email(3);
		setStatus(second, "Cancelled", 200);
		assertSays(email(4), "We're sorry", "#" + second);
	}

	@Test
	void unconfirmedAddressGetsNoOrderEmails() {
		User customer = userRepository.findByEmail("shopper@example.com").orElseThrow();
		customer.setEmailConfirmed(false);
		userRepository.save(customer);
		int id = order(1).then().statusCode(201).extract().path("id");
		setStatus(id, "Shipped", 200);
		verify(mailSender, after(500).never()).send(any(SimpleMailMessage.class));
	}

	@Test
	void refusedOrderSendsNothing() {
		order(5).then().statusCode(400); // only 4 in stock
		verify(mailSender, after(500).never()).send(any(SimpleMailMessage.class));
	}

	@Test
	void brokenMailServerDoesNotAffectOrders() {
		doThrow(new MailSendException("down")).when(mailSender).send(any(SimpleMailMessage.class));
		order(1).then().statusCode(201);
		email(1);
		as(shopper).get("/api/orders").then().body("size()", org.hamcrest.Matchers.equalTo(1));
	}
}
