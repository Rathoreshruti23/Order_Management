package com.shrunity.Itfirm.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;

import java.time.Instant;

/** One email to every subscriber. NewsletterJob sends it. */
@Entity
@Table(name = "newsletters")
@DynamicUpdate
@Getter
@NoArgsConstructor
public class Newsletter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String subject;

    @Column(nullable = false, length = 10_000)
    private String text;

    @Column(nullable = false)
    private Instant createdAt;

    /** When someone last got it, or null. */
    private Instant lastSentAt;

    /** Null while it is being sent. */
    private Instant finishedAt;

    @Column(nullable = false)
    private int sent;

    /** How many people may not have got it. */
    @Column(nullable = false)
    private int failed;

    public Newsletter(String subject, String text) {
        this.subject = subject;
        this.text = text;
        this.createdAt = Instant.now();
    }
}
