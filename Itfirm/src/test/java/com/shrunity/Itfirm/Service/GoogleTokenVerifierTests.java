package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.exception.GoogleUnavailableException;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

class GoogleTokenVerifierTests {

	@Test
	void customersDoNotWaitWhileGoogleIsSilent() throws IOException {
		try (ServerSocket silent = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) { // never answers
			GoogleTokenVerifier verifier = new GoogleTokenVerifier(RestClient.builder(), "shop",
					"http://localhost:" + silent.getLocalPort());
			String token = Jwts.builder().header().keyId("key-1").and().subject("1")
					.signWith(Jwts.SIG.RS256.keyPair().build().getPrivate()).compact();
			CompletableFuture<Void> background = CompletableFuture.runAsync(verifier::refreshKeys);
			assertTimeout(Duration.ofSeconds(2),
					() -> assertThrows(GoogleUnavailableException.class, () -> verifier.verify(token)));
			assertFalse(background.isDone());
			background.join(); // gives up by itself, without an error
		}
	}
}
