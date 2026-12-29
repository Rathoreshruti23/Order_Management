package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.exception.GoogleSignInException;
import com.shrunity.Itfirm.exception.GoogleUnavailableException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Header;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Jwk;
import io.jsonwebtoken.security.Jwks;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.security.Key;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Checks that a token from the storefront's Google button really comes from Google, and is meant for our shop. */
@Component
public class GoogleTokenVerifier {

    /**
     * @param id          stays the same if the person changes their address
     * @param ownsEmail   whether Google runs the mailbox. Otherwise it only knows that the address was theirs once.
     */
    public record GoogleAccount(String id, String email, boolean ownsEmail, String name) {
    }

    private static final Set<String> ISSUERS = Set.of("https://accounts.google.com", "accounts.google.com");
    private static final Duration KEYS_LIFETIME = Duration.ofHours(1);

    private final RestClient http;
    private final String clientId;

    private volatile Map<String, Key> keys = Map.of();
    private Instant fetchedAt; // used by refreshKeys only

    public GoogleTokenVerifier(RestClient.Builder builder,
                               @Value("${app.google.client-id:}") String clientId,
                               @Value("${app.google.keys-url:https://www.googleapis.com/oauth2/v3/certs}") String url) {
        this.clientId = clientId.trim();
        SimpleClientHttpRequestFactory timeouts = new SimpleClientHttpRequestFactory();
        timeouts.setConnectTimeout(Duration.ofSeconds(5));
        timeouts.setReadTimeout(Duration.ofSeconds(5));
        this.http = builder.baseUrl(url).requestFactory(timeouts).build();
    }

    public GoogleAccount verify(String idToken) {
        if (clientId.isEmpty()) {
            throw new GoogleUnavailableException("GOOGLE_CLIENT_ID isn't set", null);
        }
        Claims claims;
        try {
            // Also checks that it hasn't expired
            claims = Jwts.parser().keyLocator(this::keyFor).requireAudience(clientId).clockSkewSeconds(60).build()
                    .parseSignedClaims(idToken).getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            throw refused();
        }
        String email = claims.get("email") instanceof String text ? text : "";
        if (!ISSUERS.contains(String.valueOf(claims.getIssuer())) || claims.getExpiration() == null
                || claims.getSubject() == null || claims.getSubject().isBlank()
                || !"true".equals(String.valueOf(claims.get("email_verified")))
                // Other letters can look the same to the database: e with and without an accent, for example
                || !email.matches("[!-~]+@[!-~]+") || email.length() > 255) {
            throw refused();
        }
        boolean ownsEmail = email.toLowerCase().endsWith("@gmail.com")
                || claims.get("hd") instanceof String domain && !domain.isBlank(); // a company's Google Workspace
        return new GoogleAccount(claims.getSubject(), email, ownsEmail,
                claims.get("name") instanceof String name ? name : null);
    }

    private static GoogleSignInException refused() {
        return new GoogleSignInException("We couldn't check your Google sign-in. Please try again.");
    }

    /** Null, and so refused, if it isn't one of Google's keys. */
    private Key keyFor(Header header) {
        Map<String, Key> known = keys;
        if (known.isEmpty()) {
            throw new GoogleUnavailableException("Google's keys haven't been read yet", null);
        }
        return known.get(header.get("kid"));
    }

    /**
     * Google announces new keys well before it uses them. Read in the background, so that customers never wait for
     * Google: enough of them waiting would stop the whole shop.
     */
    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
    void refreshKeys() {
        if (clientId.isEmpty() || (!keys.isEmpty() && fetchedAt.isAfter(Instant.now().minus(KEYS_LIFETIME)))) {
            return;
        }
        try {
            Map<String, Key> latest = new HashMap<>();
            for (Jwk<?> key : Jwks.setParser().build().parse(http.get().retrieve().body(String.class)).getKeys()) {
                latest.put(key.getId(), key.toKey());
            }
            keys = latest;
            fetchedAt = Instant.now();
        } catch (RuntimeException e) {
            LoggerFactory.getLogger(GoogleTokenVerifier.class).error("Couldn't read Google's keys, trying again in a "
                    + "minute. Google sign-in {}: {}", keys.isEmpty() ? "is off until then" : "still works", e.toString());
        }
    }
}
