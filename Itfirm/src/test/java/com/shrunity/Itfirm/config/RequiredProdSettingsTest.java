package com.shrunity.Itfirm.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.support.ResourcePropertySource;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RequiredProdSettingsTest {

	private static final Map<String, Object> ALL = Map.of("DB_URL", "jdbc:mysql://db.example.com:3306/shrunity",
			"DB_USERNAME", "shop", "DB_PASSWORD", "odd ${x} #1", "JWT_SECRET", "x".repeat(32));

	/** Checks the real application-prod.properties with these environment variables. */
	private static void check(Map<String, Object> variables) throws IOException {
		StandardEnvironment environment = new StandardEnvironment();
		environment.getPropertySources().forEach(s -> environment.getPropertySources().remove(s.getName()));
		environment.getPropertySources().addLast(new MapPropertySource("variables", variables));
		environment.getPropertySources().addLast(new ResourcePropertySource("classpath:application-prod.properties"));
		RequiredProdSettings settings = new RequiredProdSettings();
		settings.setEnvironment(environment);
		settings.postProcessBeanFactory(null);
	}

	@Test
	void startsWhenEverythingIsSet() {
		assertDoesNotThrow(() -> check(ALL));
	}

	@Test
	void namesWhatIsMissing() {
		Map<String, Object> variables = new HashMap<>(ALL);
		variables.remove("DB_PASSWORD");
		variables.put("DB_USERNAME", "");
		String message = assertThrows(IllegalStateException.class, () -> check(variables)).getMessage();
		assertTrue(message.endsWith(": DB_PASSWORD, DB_USERNAME"), message);
	}
}
