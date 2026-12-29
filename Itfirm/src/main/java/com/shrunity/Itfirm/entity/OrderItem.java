package com.shrunity.Itfirm.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A copy of the product as it was when ordered, so later price or name changes don't alter past orders. */
@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderItem {

    @Column(nullable = false)
    private Long productId;

    @Column(nullable = false)
    private String name;

    private String image;

    @Column(nullable = false)
    private String size;

    @Column(nullable = false)
    private String color;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private int price; // for one piece

    /** Whether these pieces were taken out of stock. Null or false for products that weren't tracked. */
    @JsonIgnore
    private Boolean stockTaken;

    /** How many of these pieces the customer is sending back, or null. */
    private Integer returnQuantity;
}
