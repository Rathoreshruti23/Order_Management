package com.shrunity.Itfirm.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name="Product")
@Data
@NoArgsConstructor
@AllArgsConstructor
@DynamicUpdate // write only what changed, so changing a product and reviewing it don't undo each other
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;


    @Column(name = "product_name", nullable = false, length = 100)
    private String productName;

    @Column(nullable = false)
    private int price;

    @Column(nullable = false)
    private String mfd;
    @Column(nullable = false)
    private String exp;

    // ---- Storefront details. Null for products that aren't sold in the online store. ----

    private String category;

    private Integer salePrice;

    private Double rating;

    private Integer reviewCount;

    private String image;

    @Column(length = 1000)
    private String description;

    private Boolean trending;

    private Boolean newArrival;

    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> sizes;

    @JdbcTypeCode(SqlTypes.JSON)
    private List<ProductColor> colors;

    @ElementCollection
    @CollectionTable(name = "product_tags", joinColumns = @JoinColumn(name = "product_id"))
    @Column(name = "tag")
    @BatchSize(size = 100)
    private List<String> tags = new ArrayList<>();

    /** What the customer pays: the sale price if there is one. */
    @JsonIgnore
    public int getSellingPrice() {
        return salePrice != null ? salePrice : price;
    }
}
