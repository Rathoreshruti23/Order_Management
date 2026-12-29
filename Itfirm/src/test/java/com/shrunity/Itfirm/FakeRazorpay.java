package com.shrunity.Itfirm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Executors;

/** Answers the Razorpay calls the shop makes. Tests add the payments a customer would have made. */
class FakeRazorpay {

	private static final ObjectMapper JSON = new ObjectMapper();
	private static final String LOGIN = "Basic " + Base64.getEncoder()
			.encodeToString("rzp_test_key:rzp-secret".getBytes(StandardCharsets.UTF_8));

	private final HttpServer server;
	final Map<String, Map<String, Object>> orders = new LinkedHashMap<>();
	final Map<String, Map<String, Object>> payments = new LinkedHashMap<>();
	final List<String> refunds = new ArrayList<>();
	volatile boolean down;
	volatile int delayMillis;

	FakeRazorpay() {
		try {
			server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		server.createContext("/v1/", this::answer);
		server.setExecutor(Executors.newCachedThreadPool(task -> {
			Thread thread = new Thread(task);
			thread.setDaemon(true);
			return thread;
		}));
		server.start();
	}

	String url() {
		return "http://localhost:" + server.getAddress().getPort() + "/v1";
	}

	synchronized void reset() {
		orders.clear();
		payments.clear();
		refunds.clear();
		down = false;
		delayMillis = 0;
	}

	synchronized String pay(String orderId, String status, int amount) {
		String id = "pay_" + (payments.size() + 1);
		payments.put(id, new HashMap<>(Map.of("id", id, "entity", "payment", "order_id", orderId, "status", status,
				"amount", amount, "currency", "INR", "amount_refunded", 0, "method", "upi")));
		return id;
	}

	private void answer(HttpExchange call) throws IOException {
		try {
			Thread.sleep(delayMillis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		answerNow(call);
	}

	private synchronized void answerNow(HttpExchange call) throws IOException {
		String[] path = call.getRequestURI().getPath().substring("/v1/".length()).split("/");
		byte[] sent = call.getRequestBody().readAllBytes();
		Map<?, ?> body = sent.length == 0 ? Map.of() : JSON.readValue(sent, Map.class);
		Object answer = null;
		int status = 200;
		if (down) {
			status = 502;
		} else if (!LOGIN.equals(call.getRequestHeaders().getFirst("Authorization"))) {
			status = 401;
		} else {
			String route = call.getRequestMethod() + " " + path[0] + (path.length > 2 ? " " + path[2] : "");
			switch (route) {
				case "POST orders" -> {
					String id = "order_" + (orders.size() + 1);
					Map<String, Object> order = new HashMap<>(Map.of("id", id, "entity", "order", "status", "created"));
					body.forEach((k, v) -> order.put((String) k, v));
					orders.put(id, order);
					answer = order;
				}
				case "GET orders payments" -> {
					List<?> items = payments.values().stream().filter(p -> p.get("order_id").equals(path[1])).toList();
					answer = Map.of("entity", "collection", "count", items.size(), "items", items);
				}
				case "GET payments" -> answer = payments.get(path[1]);
				case "POST payments capture" -> {
					payments.get(path[1]).put("status", "captured");
					answer = payments.get(path[1]);
				}
				case "POST payments refund" -> {
					Map<String, Object> payment = payments.get(path[1]);
					payment.put("amount_refunded", body.get("amount"));
					payment.put("status", "refunded");
					refunds.add(path[1] + ":" + body.get("amount"));
					answer = Map.of("id", "rfnd_1", "entity", "refund");
				}
				default -> status = 404;
			}
		}
		byte[] out = JSON.writeValueAsBytes(answer == null ? Map.of("error", Map.of("code", "TEST")) : answer);
		call.getResponseHeaders().add("Content-Type", "application/json");
		call.sendResponseHeaders(status, out.length);
		call.getResponseBody().write(out);
		call.close();
	}
}
