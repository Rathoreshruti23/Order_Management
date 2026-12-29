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
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.security.Key;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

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
    private static final Duration KEYS_LIFETIME = Duration.ofHours(6);
    // Stops made-up tokens from making us ask Google over and over
    private static final Duration MIN_WAIT = Duration.ofSeconds(10);

    private final RestClient http;
    private final String clientId;

    private Map<String, Key> keys = Map.of();
    private Instant fetchedAt = Instant.MIN;
    private Instant triedAt = Instant.MIN;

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

    /** Google changes its keys every few weeks. Null, and so refused, if it isn't one of them. */
    private synchronized Key keyFor(Header header) {
        Object id = header.get("kid");
        Instant now = Instant.now();
        if ((!keys.containsKey(id) || fetchedAt.isBefore(now.minus(KEYS_LIFETIME)))
                && triedAt.isBefore(now.minus(MIN_WAIT))) {
            triedAt = now;
            try {
                Map<String, Key> latest = new HashMap<>();
                for (Jwk<?> key : Jwks.setParser().build().parse(http.get().retrieve().body(String.class))
                        .getKeys()) {
                    latest.put(key.getId(), key.toKey());
                }
                keys = latest;
                fetchedAt = now;
            } catch (RuntimeException e) {
                if (keys.isEmpty()) {
                    throw new GoogleUnavailableException("Couldn't read Google's keys", e);
                }
                LoggerFactory.getLogger(GoogleTokenVerifier.class)
                        .warn("Couldn't read Google's keys, so using the ones from {}", fetchedAt, e);
            }
        }
        if (keys.isEmpty()) {
            throw new GoogleUnavailableException("Couldn't read Google's keys a moment ago", null);
        }
        return keys.get(id);
    }
}
