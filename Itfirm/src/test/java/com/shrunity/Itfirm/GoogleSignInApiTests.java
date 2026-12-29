package com.shrunity.Itfirm;

import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.Service.GoogleTokenVerifier;
import com.shrunity.Itfirm.entity.User;
import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Jwks;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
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

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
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
class GoogleSignInApiTests {

	private static final String CLIENT_ID = "shop.apps.googleusercontent.com";
	private static final KeyPair GOOGLE = Jwts.SIG.RS256.keyPair().build();
	private static final String GMAIL = "asha@gmail.com";

	@DynamicPropertySource
	static void google(DynamicPropertyRegistry settings) throws IOException {
		var key = Jwks.builder().key((RSAPublicKey) GOOGLE.getPublic()).id("key-1").build();
		byte[] keys = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsBytes(Map.of("keys", List.of(key)));
		HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		server.createContext("/", exchange -> {
			exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
			exchange.sendResponseHeaders(200, keys.length);
			exchange.getResponseBody().write(keys);
			exchange.close();
		});
		server.start();
		settings.add("app.google.client-id", () -> CLIENT_ID);
		settings.add("app.google.keys-url", () -> "http://localhost:" + server.getAddress().getPort() + "/certs");
	}

	@LocalServerPort
	private int port;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private GoogleTokenVerifier verifier;
	@MockitoBean
	private JavaMailSender mailSender;

	@BeforeEach
	void readKeys() { // the app does this in the background, which may not have happened yet
		org.springframework.test.util.ReflectionTestUtils.invokeMethod(verifier, "refreshKeys");
	}

	@AfterEach
	void cleanUp() {
		userRepository.deleteAll();
	}

	private static Map<String, Object> claims(String id, String email) {
		return new HashMap<>(Map.of("iss", "https://accounts.google.com", "aud", CLIENT_ID, "sub", id, "email", email,
				"email_verified", true, "name", "Asha Rao", "exp", Instant.now().plusSeconds(3600).getEpochSecond()));
	}

	private static String token(Map<String, Object> claims) {
		return Jwts.builder().header().keyId("key-1").and().claims(claims).signWith(GOOGLE.getPrivate()).compact();
	}

	private ValidatableResponse post(String path, Map<String, String> body) {
		return given().port(port).contentType(ContentType.JSON).body(body).post("/api/auth/" + path).then();
	}

	private ValidatableResponse signIn(String id, String email) {
		return post("google", Map.of("idToken", token(claims(id, email))));
	}

	private void register(String email, boolean confirmed) {
		post("register", Map.of("fullName", "Typed Name", "email", email, "password", "secret123")).statusCode(200);
		User user = userRepository.findByEmail(email).orElseThrow();
		user.setEmailConfirmed(confirmed);
		userRepository.save(user);
	}

	private ValidatableResponse logIn(String email) {
		return post("login", Map.of("email", email, "password", "secret123"));
	}

	private ValidatableResponse me(String session) {
		return given().port(port).header("Authorization", "Bearer " + session).get("/api/auth/me").then();
	}

	@Test
	void createsAnAccountOnceAndSignsIn() {
		String session = signIn("1", GMAIL).statusCode(200).body("user.fullName", equalTo("Asha Rao"))
				.body("user.admin", equalTo(false)).body("user.confirmEmail", equalTo(false))
				.body("passwordRemoved", equalTo(false)).extract().path("token");
		me(session).statusCode(200).body("email", equalTo(GMAIL));
		// The same Google account after its address changed
		signIn("1", "asha.rao@gmail.com").statusCode(200).body("user.email", equalTo(GMAIL));
		assertEquals(1, userRepository.count());
		verify(mailSender, after(300).never()).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));
	}

	@Test
	void joinsAConfirmedAccountAndKeepsItsPassword() {
		register(GMAIL, true);
		signIn("1", "Asha@gmail.com".toLowerCase()).statusCode(200).body("passwordRemoved", equalTo(false))
				.body("user.fullName", equalTo("Typed Name"));
		logIn(GMAIL).statusCode(200);
		// Another Google account with the same address, for example a colleague who got it later
		signIn("2", GMAIL).statusCode(400).body("error", containsString("already an account"));
		assertEquals(1, userRepository.count());
	}

	@Test
	void someoneWhoSignedUpWithTheAddressFirstLosesAccess() {
		register(GMAIL, false);
		String attacker = logIn(GMAIL).statusCode(200).extract().path("token");
		signIn("1", GMAIL).statusCode(200).body("passwordRemoved", equalTo(true))
				.body("user.fullName", equalTo("Asha Rao"));
		logIn(GMAIL).statusCode(not(200));
		me(attacker).statusCode(401);
		signIn("1", GMAIL).statusCode(200).body("passwordRemoved", equalTo(false));
	}

	@Test
	void anAddressGoogleDoesNotRunIsNotEnoughToJoinAnAccount() {
		register("boss@example.com", true);
		signIn("1", "boss@example.com").statusCode(400).body("error", containsString("already an account"));
		Map<String, Object> workspace = claims("1", "boss@example.com");
		workspace.put("hd", "example.com");
		post("google", Map.of("idToken", token(workspace))).statusCode(200);
	}

	@Test
	void theOwnerOfAnUnprovenAddressCanTakeItBack() {
		signIn("1", "asha@example.com").statusCode(200).body("user.confirmEmail", equalTo(true));
		ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender, timeout(5000).times(1)).send(sent.capture());
		assertEquals("Confirm your email address", sent.getValue().getSubject());
		post("forgot-password", Map.of("email", "asha@example.com")).statusCode(202);
		verify(mailSender, timeout(5000).times(2)).send(sent.capture());
		String link = sent.getValue().getText().replaceAll("(?s).*#token=([\\w-]{43}).*", "$1");
		post("reset-password", Map.of("token", link, "password", "secret123")).statusCode(204);
		logIn("asha@example.com").statusCode(200);
		signIn("1", "asha@example.com").statusCode(400);
	}

	@Test
	void refusesTokensThatAreNotFromGoogleForThisShop() {
		Map<String, Object> bad = Map.of(
				"aud", "another-shop.apps.googleusercontent.com",
				"iss", "https://evil.example",
				"exp", Instant.now().minus(Duration.ofMinutes(5)).getEpochSecond(),
				"email_verified", false,
				"sub", "",
				"email", "\u00e9lan@gmail.com");
		bad.forEach((name, value) -> {
			Map<String, Object> claims = claims("1", GMAIL);
			claims.put(name, value);
			assertRefused(name, token(claims));
			claims.remove(name);
			assertRefused("no " + name, token(claims));
		});
		Map<String, Object> good = claims("1", GMAIL);
		KeyPair other = Jwts.SIG.RS256.keyPair().build();
		assertRefused("other key", Jwts.builder().header().keyId("key-1").and().claims(good).signWith(other.getPrivate()).compact());
		assertRefused("unknown key", Jwts.builder().header().keyId("key-2").and().claims(good).signWith(GOOGLE.getPrivate()).compact());
		assertRefused("unsigned", Jwts.builder().claims(good).compact());
		// Signed with Google's public key as if it were a shared secret
		assertRefused("wrong kind", hmac(token(good)));
		assertRefused("nonsense", "nonsense");
		assertRefused("empty", "");
		post("google", Map.of()).statusCode(400);
		assertEquals(0, userRepository.count());
	}

	private static String hmac(String token) {
		try {
			Base64.Encoder base64 = Base64.getUrlEncoder().withoutPadding();
			String content = base64.encodeToString("{\"alg\":\"HS256\",\"kid\":\"key-1\"}".getBytes(StandardCharsets.UTF_8))
					+ "." + token.split("\\.")[1];
			javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
			mac.init(new javax.crypto.spec.SecretKeySpec(GOOGLE.getPublic().getEncoded(), "HmacSHA256"));
			return content + "." + base64.encodeToString(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
		} catch (java.security.GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	private void assertRefused(String why, String token) {
		assertEquals(400, post("google", Map.of("idToken", token)).extract().statusCode(), why);
	}

	@Test
	void turnedOffAccountsStayOut() {
		register(GMAIL, true);
		User user = userRepository.findByEmail(GMAIL).orElseThrow();
		user.setEnabled(false);
		userRepository.save(user);
		signIn("1", GMAIL).statusCode(400).body("error", containsString("turned off"));
	}

	@Test
	void signingUpTwiceAtOnceMakesOneAccount() throws Exception {
		signInTogether(false);
	}

	@Test
	void connectingAnAccountTwiceAtOnceWorksBothTimes() throws Exception {
		signInTogether(true);
	}

	private void signInTogether(boolean accountExists) throws Exception {
		ExecutorService browser = Executors.newFixedThreadPool(4);
		try {
			for (int round = 1; round <= 5; round++) { // it depends on timing, so try a few times
				String id = "r" + round;
				if (accountExists) {
					register(id + "@gmail.com", true);
				}
				CyclicBarrier together = new CyclicBarrier(4);
				List<Future<Integer>> requests = IntStream.range(0, 4).mapToObj(i -> browser.submit(() -> {
					together.await();
					return signIn(id, id + "@gmail.com").extract().statusCode();
				})).toList();
				for (Future<Integer> request : requests) {
					assertEquals(200, request.get());
				}
				assertEquals(round, userRepository.count());
			}
		} finally {
			browser.shutdownNow();
		}
	}
}
