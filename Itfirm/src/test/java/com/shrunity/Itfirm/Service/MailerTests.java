package com.shrunity.Itfirm.Service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Sends to a small mail server that misbehaves in different ways. */
@Timeout(30)
class MailerTests {

	/** What the server does: null closes the connection, and "" doesn't answer. */
	private record Answers(String recipient, String message, String quit) {
	}

	private static final String OK = "250 OK";

	private Mailer.Result send(Answers answers) throws IOException {
		try (ServerSocket server = new ServerSocket(0)) {
			new Thread(() -> serve(server, answers)).start();
			return mailer(server.getLocalPort()).send("asha@example.com", "Hi", "Hello");
		}
	}

	private static Mailer mailer(int port) {
		JavaMailSenderImpl sender = new JavaMailSenderImpl();
		sender.setHost("localhost");
		sender.setPort(port);
		sender.getJavaMailProperties().setProperty("mail.smtp.timeout", "500");
		sender.getJavaMailProperties().setProperty("mail.smtp.connectiontimeout", "500");
		return new Mailer(new StaticListableBeanFactory(Map.of("sender", sender)).getBeanProvider(JavaMailSender.class),
				"shop@example.com", "http://localhost", false);
	}

	private static void serve(ServerSocket server, Answers answers) {
		try (Socket socket = server.accept();
			 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
			answer(socket, "220 test");
			boolean inMessage = false;
			for (String line; (line = in.readLine()) != null; ) {
				String answer;
				if (inMessage) {
					if (!line.equals(".")) {
						continue;
					}
					inMessage = false;
					answer = answers.message();
				} else if (line.equals("DATA")) {
					inMessage = true;
					answer = "354 Go on";
				} else if (line.startsWith("RCPT")) {
					answer = answers.recipient();
				} else {
					answer = line.equals("QUIT") ? answers.quit() : OK;
				}
				if (answer == null) {
					return;
				}
				answer(socket, answer);
			}
		} catch (IOException e) {
			// the client left
		}
	}

	private static void answer(Socket socket, String text) throws IOException {
		if (!text.isEmpty()) {
			socket.getOutputStream().write((text + "\r\n").getBytes(StandardCharsets.UTF_8));
		}
	}

	@Test
	void sent() throws IOException {
		assertEquals(Mailer.Result.SENT, send(new Answers(OK, OK, "221 Bye")));
		assertEquals(Mailer.Result.SENT, send(new Answers(OK, OK, null)));
	}

	@Test
	void refused() throws IOException {
		assertEquals(Mailer.Result.FAILED, send(new Answers("550 No such person", OK, "221 Bye")));
		assertEquals(Mailer.Result.FAILED, send(new Answers(OK, "452 Daily limit reached", "221 Bye")));
	}

	@Test
	void mayHaveArrived() throws IOException {
		assertEquals(Mailer.Result.UNCLEAR, send(new Answers(OK, "", "")));
		assertEquals(Mailer.Result.UNCLEAR, send(new Answers(OK, null, null)));
	}

	@Test
	void cannotConnect() throws IOException {
		int port;
		try (ServerSocket closed = new ServerSocket(0)) {
			port = closed.getLocalPort();
		}
		assertEquals(Mailer.Result.FAILED, mailer(port).send("asha@example.com", "Hi", "Hello"));
	}
}
