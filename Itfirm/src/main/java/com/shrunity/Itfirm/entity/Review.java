package com.shrunity.Itfirm.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;

/** What a customer thinks of a product they received. One per customer and product. */
@Entity
@Table(name = "reviews", uniqueConstraints = @UniqueConstraint(columnNames = {"product_id", "user_id"}))
@Getter
@Setter
public class Review {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    /** 1 to 5 stars. */
    @Column(nullable = false)
    private int rating;

    /** Null if the customer gave only stars. */
    @Column(length = 1000)
    private String text;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    /** Hidden by an admin: only its author and admins see it, and it doesn't count towards the product's rating. */
    @Column(nullable = false)
    private boolean hidden;
}
