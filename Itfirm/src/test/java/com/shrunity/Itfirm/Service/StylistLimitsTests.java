package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.exception.StylistUnavailableException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertThrows;

class StylistLimitsTests {

	@Test
	void startAgainAfterAnHourAndADay() {
		StylistLimits limits = new StylistLimits(2, 3);
		Instant now = Instant.now();
		limits.count("a", now);
		limits.count("a", now);
		assertThrows(StylistUnavailableException.class, () -> limits.count("a", now));
		limits.count("b", now);
		assertThrows(StylistUnavailableException.class, () -> limits.count("c", now)); // the shop's limit
		assertThrows(StylistUnavailableException.class, () -> limits.count("a", now.plus(Duration.ofHours(2))));
		limits.count("a", now.plus(Duration.ofHours(25)));
	}
}
