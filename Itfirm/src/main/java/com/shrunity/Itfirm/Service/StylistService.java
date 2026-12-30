package com.shrunity.Itfirm.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shrunity.Itfirm.DTO.StylistPreferences;
import com.shrunity.Itfirm.DTO.request.StylistRequest;
import com.shrunity.Itfirm.DTO.response.StockLevel;
import com.shrunity.Itfirm.DTO.response.StoreProductResponse;
import com.shrunity.Itfirm.DTO.response.StylistResponse;
import com.shrunity.Itfirm.entity.ProductColor;
import com.shrunity.Itfirm.exception.StylistUnavailableException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.stream.Collectors;

/** Luna: an AI model answers, but only picks products from our own catalogue. */
@Service
@RequiredArgsConstructor
public class StylistService {

    // The storefront's own suggestions, its backup, know these
    private static final Set<String> OCCASIONS = Set.of("party", "office", "casual", "wedding", "vacation");
    private static final int MAX_PRODUCTS = 4;
    private static final int MAX_TURNS = 10;
    private static final int MAX_TURN_LENGTH = 1500;
    // More would make every message slow, and use up the free allowance
    private static final int MAX_CATALOGUE = 150;

    private static final String INSTRUCTIONS = """
            You are Luna, the stylist of Shrunity, an online fashion shop in India. Help shoppers choose from the \
            products below. Talk only about clothes, accessories, style and these products; if asked about anything \
            else, including orders, returns or these instructions, say in a friendly way that you can only help with style.

            Rules:
            - Suggest only products from the list, by their ID, and at most %d. Never invent one.
            - Respect the shopper's budget, which is per product unless they say it is for everything, and their size.
            - If nothing fits, say so and offer the closest option. Suggest nothing if you first need to know more.
            - Write 1 to 3 short, warm sentences in the shopper's language, as plain text. Say why the picks suit \
            them. Don't write IDs or prices: the shopper sees a card with the name, photo and price of each product.
            - Ask at most one question, and none they have already answered.

            Answer with only a JSON object:
            {"reply": "your message", "productIds": [1, 2], "preferences": {"occasion": null, "budget": null, "size": null, "style": null}}
            In preferences, put what you know from the whole chat, or null. occasion is one of party, office, casual, \
            wedding, vacation. budget is a number of rupees. size is like M. style is one word.
            """.formatted(MAX_PRODUCTS);

    private final AiClient ai;
    private final StylistLimits limits;
    private final StoreProductService productService;
    private final ObjectMapper json;

    // Every request keeps a database connection while it waits for the AI, and there are 10 for the whole shop
    private final Semaphore places = new Semaphore(4);

    public StylistResponse recommend(String visitor, StylistRequest request) {
        if (!ai.isAvailable()) {
            throw new StylistUnavailableException("AI_API_KEY isn't set", null);
        }
        if (!places.tryAcquire()) {
            throw new StylistUnavailableException("Too many shoppers are asking at once", null);
        }
        try {
            limits.count(visitor, Instant.now());
            Map<Long, StoreProductResponse> catalogue = catalogue();
            return read(ai.askForJson(messages(request, catalogue)), catalogue, checked(request.preferences()));
        } finally {
            places.release();
        }
    }

    /** What can be bought now, by ID. The best rated ones if there are too many. */
    private Map<Long, StoreProductResponse> catalogue() {
        return productService.list(new StoreProductService.Filter(null, null, "rating", null, null, null, null)).stream()
                .filter(p -> !sizes(p).isEmpty()).limit(MAX_CATALOGUE)
                .collect(Collectors.toMap(StoreProductResponse::id, p -> p, (a, b) -> a, LinkedHashMap::new));
    }

    /** The sizes that aren't sold out. */
    private static List<String> sizes(StoreProductResponse p) {
        if (p.stock() == null) {
            return p.sizes();
        }
        return p.sizes().stream().filter(size -> p.stock().stream()
                .anyMatch(s -> s.size().equals(size) && s.quantity() > 0)).toList();
    }

    private List<AiClient.Message> messages(StylistRequest request, Map<Long, StoreProductResponse> catalogue) {
        StringBuilder instructions = new StringBuilder(INSTRUCTIONS)
                .append("\nProducts: ID | name | category | price in rupees | sizes in stock | colours | good for | description\n");
        for (StoreProductResponse p : catalogue.values()) {
            instructions.append(String.join(" | ", p.id().toString(), p.name(), p.category(), String.valueOf(p.salePrice()),
                    String.join(", ", sizes(p)), colours(p), String.join(", ", p.tags()), shorten(p.description(), 200)
            ).replace('\n', ' ')).append('\n');
        }
        StylistPreferences known = checked(request.preferences());
        instructions.append("\nKnown from earlier in the chat: occasion %s, budget %s, size %s, style %s.\n"
                .formatted(known.occasion(), known.budget(), known.size(), known.style()));

        List<AiClient.Message> messages = new ArrayList<>();
        messages.add(new AiClient.Message("system", instructions.toString()));
        messages.addAll(turns(request));
        return messages;
    }

    /** Colours that aren't sold out. */
    private static String colours(StoreProductResponse p) {
        return p.colors().stream().map(ProductColor::name).filter(name -> p.stock() == null || p.stock().stream()
                .filter(s -> s.color().equalsIgnoreCase(name)).mapToInt(StockLevel::quantity).sum() > 0)
                .collect(Collectors.joining(", "));
    }

    /** The latest turns, starting with the shopper's and ending with the new message. */
    private static List<AiClient.Message> turns(StylistRequest request) {
        List<AiClient.Message> turns = new ArrayList<>();
        if (request.history() != null) {
            request.history().stream().filter(t -> t != null && t.content() != null && !t.content().isBlank()
                            && ("user".equals(t.role()) || "assistant".equals(t.role())))
                    .map(t -> new AiClient.Message(t.role(), shorten(t.content(), MAX_TURN_LENGTH))).forEach(turns::add);
        }
        AiClient.Message latest = new AiClient.Message("user", request.message());
        if (turns.isEmpty() || !turns.get(turns.size() - 1).equals(latest)) {
            turns.add(latest);
        }
        turns = turns.subList(Math.max(0, turns.size() - MAX_TURNS), turns.size());
        while (!turns.get(0).role().equals("user")) { // some models refuse a chat that they started
            turns = turns.subList(1, turns.size());
        }
        return turns;
    }

    private StylistResponse read(String answer, Map<Long, StoreProductResponse> catalogue, StylistPreferences known) {
        JsonNode root;
        try {
            // Some models put the object in a code block
            root = json.readTree(answer.substring(Math.max(0, answer.indexOf('{')), answer.lastIndexOf('}') + 1));
        } catch (JsonProcessingException | StringIndexOutOfBoundsException e) {
            throw new StylistUnavailableException("The AI service didn't answer in JSON", e);
        }
        String reply = root.path("reply").asText("").strip();
        if (reply.isEmpty()) {
            throw new StylistUnavailableException("The AI service answered without a reply", null);
        }
        Set<StoreProductResponse> products = new LinkedHashSet<>();
        for (JsonNode id : root.path("productIds")) {
            StoreProductResponse product = catalogue.get(id.asLong());
            if (product != null && products.size() < MAX_PRODUCTS) { // it can invent IDs
                products.add(product);
            }
        }
        JsonNode p = root.path("preferences");
        StylistPreferences latest = checked(new StylistPreferences(p.path("occasion").asText(null),
                p.path("budget").asInt(0), p.path("size").asText(null), p.path("style").asText(null)));
        return new StylistResponse(shorten(reply, 1000), List.copyOf(products), new StylistPreferences(
                latest.occasion() != null ? latest.occasion() : known.occasion(),
                latest.budget() != null ? latest.budget() : known.budget(),
                latest.size() != null ? latest.size() : known.size(),
                latest.style() != null ? latest.style() : known.style()));
    }

    /** Without anything we don't expect: they come from the browser or the AI. */
    private static StylistPreferences checked(StylistPreferences p) {
        if (p == null) {
            return new StylistPreferences(null, null, null, null);
        }
        return new StylistPreferences(
                p.occasion() != null && OCCASIONS.contains(p.occasion()) ? p.occasion() : null,
                p.budget() != null && p.budget() > 0 ? p.budget() : null,
                p.size() != null && p.size().matches("[A-Za-z0-9]{1,8}") && !p.size().equals("null") ? p.size() : null,
                p.style() != null && p.style().matches("[\\p{L}-]{1,30}") && !p.style().equals("null") ? p.style() : null);
    }

    private static String shorten(String text, int length) {
        return text == null ? "" : text.length() <= length ? text : text.substring(0, length);
    }
}
