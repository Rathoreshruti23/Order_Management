package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.exception.StylistUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Keeps one visitor from using up the AI service's free messages, and the shop from a large bill. Kept in memory, so
 * a restart starts counting again.
 */
@Component
public class StylistLimits {

    private final int perVisitor;
    private final int perDay;

    private final Map<String, Integer> visitors = new HashMap<>();
    private Instant hourStart = Instant.MIN;
    private Instant dayStart = Instant.MIN;
    private int today;

    public StylistLimits(@Value("${app.ai.visitor-limit:20}") int perVisitor, @Value("${app.ai.daily-limit:200}") int perDay) {
        this.perVisitor = perVisitor;
        this.perDay = perDay;
    }

    /** Counts a message, or refuses it. */
    synchronized void count(String visitor, Instant now) {
        if (hourStart.isBefore(now.minus(Duration.ofHours(1)))) {
            hourStart = now;
            visitors.clear();
        }
        if (dayStart.isBefore(now.minus(Duration.ofDays(1)))) {
            dayStart = now;
            today = 0;
        }
        if (today >= perDay) {
            throw new StylistUnavailableException("The shop's daily limit of " + perDay + " AI messages is reached", null);
        }
        if (visitors.getOrDefault(visitor, 0) >= perVisitor) {
            throw new StylistUnavailableException("A visitor reached the hourly limit of " + perVisitor + " AI messages", null);
        }
        today++;
        visitors.merge(visitor, 1, Integer::sum);
    }
}
