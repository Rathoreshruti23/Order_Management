package com.shrunity.Itfirm.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

import java.time.Instant;

/** Someone who asked for the newsletter. Unsubscribing deletes them. */
@Entity
@Table(name = "newsletter_subscribers")
@DynamicUpdate // write only what changed, so confirming and sending don't undo each other
@Getter
@Setter
@NoArgsConstructor
public class Subscriber {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    /** In every link we email them. Not hashed, because each newsletter needs it, and it only joins or leaves the list. */
    @Column(nullable = false, unique = true, length = 64)
    private String token;

    /** Newsletters go only to people who opened the link in our email, so nobody can sign up someone else. */
    @Column(nullable = false)
    private boolean confirmed;

    /** When we last emailed them the link to confirm. */
    @Column(nullable = false)
    private Instant requestedAt;

    /** The latest newsletter they don't need any more: they got it, or it's from before they joined. */
    @Column(nullable = false)
    private long lastNewsletterId;

    /** When sending to them last failed, or null. */
    private Instant failedAt;

    public Subscriber(String email, String token, Instant requestedAt) {
        this.email = email;
        this.token = token;
        this.requestedAt = requestedAt;
    }
}
