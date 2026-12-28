package com.shrunity.Itfirm;

import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.Repository.UploadedImageRepository;
import com.shrunity.Itfirm.Repository.UserRepository;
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

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ImageApiTests {

	@LocalServerPort
	private int port;
	@Autowired
	private UploadedImageRepository imageRepository;
	@Autowired
	private ProductRepository productRepository;
	@Autowired
	private UserRepository userRepository;

	private String shopper;
	private String admin;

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
		productRepository.deleteAll();
		imageRepository.deleteAll();
		userRepository.deleteAll();
	}

	private String signUp(String email) {
		Map<String, String> account = Map.of("fullName", "Test", "email", email, "password", "secret123");
		given().contentType(ContentType.JSON).body(account).post("/api/auth/register").then().statusCode(200);
		return given().contentType(ContentType.JSON).body(account).post("/api/auth/login").path("token");
	}

	private static byte[] photo(String format, int width, int height) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, out);
		return out.toByteArray();
	}

	private ValidatableResponse upload(String token, byte[] content, String type) {
		return given().header("Authorization", "Bearer " + token)
				.multiPart("file", "photo.jpg", content, type).post("/api/admin/images").then();
	}

	@Test
	void uploadedPhotoIsPublicAndUsableForAProduct() throws IOException {
		for (String format : List.of("jpeg", "png")) {
			byte[] photo = photo(format, 30, 40);
			// The type the browser claims is ignored
			String image = upload(admin, photo, "text/html").statusCode(201).extract().path("image");
			byte[] served = given().get("/api" + image).then().statusCode(200)
					.contentType("image/" + format)
					.header("Cache-Control", allOf(containsString("immutable"), containsString("public")))
					.header("X-Content-Type-Options", "nosniff")
					.extract().asByteArray();
			assertArrayEquals(photo, served);

			given().header("Authorization", "Bearer " + admin).contentType(ContentType.JSON)
					.body(Map.of("name", "Dress " + format, "category", "dresses", "price", 1000, "sizes", List.of("M"),
							"colors", List.of(Map.of("name", "Red", "hex", "#AA0000")), "image", image, "description", "x"))
					.post("/api/products").then().statusCode(201).body("image", equalTo(image));
		}
	}

	@Test
	void samePhotoIsStoredOnce() throws IOException {
		byte[] photo = photo("jpeg", 30, 40);
		String first = upload(admin, photo, "image/jpeg").extract().path("image");
		upload(admin, photo, "image/jpeg").statusCode(201).body("image", equalTo(first));
		assertEquals(1, imageRepository.count());
	}

	@Test
	void onlyAdminsUpload() throws IOException {
		byte[] photo = photo("jpeg", 30, 40);
		upload(shopper, photo, "image/jpeg").statusCode(403);
		given().multiPart("file", "photo.jpg", photo, "image/jpeg").post("/api/admin/images").then().statusCode(401);
		assertEquals(0, imageRepository.count());
	}

	@Test
	void otherFilesAreRefused() throws IOException {
		upload(admin, "<script>alert(1)</script>".getBytes(), "image/jpeg").statusCode(400)
				.body("error", containsString("JPEG or PNG"));
		upload(admin, new byte[0], "image/jpeg").statusCode(400);
		upload(admin, Arrays.copyOf(photo("png", 30, 40), 12), "image/png").statusCode(400);
		upload(admin, photo("gif", 30, 40), "image/gif").statusCode(400);
		upload(admin, photo("png", 6001, 1), "image/png").statusCode(400).body("error", containsString("6000"));
		upload(admin, new byte[5 * 1024 * 1024 + 1], "image/jpeg").statusCode(413).body("error", containsString("5 MB"));
		assertEquals(0, imageRepository.count());
	}

	@Test
	void unknownPhotoIsNotFound() {
		given().get("/api/images/nothing").then().statusCode(404);
	}
}
