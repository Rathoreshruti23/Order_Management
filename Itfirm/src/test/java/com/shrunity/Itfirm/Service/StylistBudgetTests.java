package com.shrunity.Itfirm.Service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StylistBudgetTests {

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"a dress under 3000 | 3000", "under ₹3,000 please | 3000", "my budget is 2.5k | 2500", "₹4,500 | 4500",
			"rs. 800 max | 800", "2000 rupees | 2000", "3000 tak dikhao | 3000", "1500 | 1500", "budget: 5k | 5000",
			"under 999999999 | 10000000", "within 0 |", "size 40 jeans |", "2 dresses for my 5 cousins |", "hi |"})
	void readsTheBudget(String message, Integer budget) {
		assertEquals(budget, StylistService.budget(message));
	}
}
