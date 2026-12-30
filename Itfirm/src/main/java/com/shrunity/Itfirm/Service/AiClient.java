package com.shrunity.Itfirm.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.shrunity.Itfirm.exception.StylistUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Asks an AI model. Google Gemini by default, but others, such as Groq and Ollama, understand the same calls:
 * change the address, key and model in the settings to use them.
 */
@Component
public class AiClient {

    /** role is system (our instructions), user or assistant. */
    public record Message(String role, String content) {
    }

    private final RestClient http;
    private final String model;
    private final String reasoningEffort;
    private final boolean available;

    public AiClient(RestClient.Builder builder,
                    @Value("${app.ai.key:}") String key,
                    @Value("${app.ai.url:https://generativelanguage.googleapis.com/v1beta/openai}") String url,
                    @Value("${app.ai.model:gemini-flash-latest}") String model,
                    @Value("${app.ai.reasoning-effort:low}") String reasoningEffort,
                    @Value("${app.ai.timeout-seconds:20}") int timeoutSeconds) {
        this.available = !key.isBlank();
        this.model = model.trim();
        this.reasoningEffort = reasoningEffort.trim();
        SimpleClientHttpRequestFactory timeouts = new SimpleClientHttpRequestFactory();
        timeouts.setConnectTimeout(Duration.ofSeconds(5));
        timeouts.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        this.http = builder.baseUrl(url.trim()).requestFactory(timeouts)
                .defaultHeaders(h -> h.setBearerAuth(key.trim())).build();
    }

    public boolean isAvailable() {
        return available;
    }

    /** Returns the model's answer: JSON that should follow the schema, though not every service sees to that. */
    public String askForJson(List<Message> messages, Map<String, Object> schema) {
        Map<String, Object> body = new HashMap<>(Map.of("model", model, "messages", messages, "max_tokens", 4000,
                "response_format", Map.of("type", "json_schema",
                        "json_schema", Map.of("name", "answer", "schema", schema))));
        if (!reasoningEffort.isEmpty()) {
            body.put("reasoning_effort", reasoningEffort);
        }
        JsonNode answer;
        try {
            answer = http.post().uri("/chat/completions").contentType(MediaType.APPLICATION_JSON).body(body)
                    .retrieve().body(JsonNode.class);
        } catch (RestClientException e) {
            throw new StylistUnavailableException("The AI service didn't answer", e);
        }
        String text = answer == null ? "" : answer.at("/choices/0/message/content").asText("");
        if (text.isBlank()) {
            throw new StylistUnavailableException("The AI service sent an empty answer", null);
        }
        return text;
    }
}
