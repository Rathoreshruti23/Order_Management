package com.shrunity.Itfirm.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * A product photo uploaded by an admin. Photos are kept when a product changes or is deleted, because past
 * orders still show them.
 */
@Entity
@Table(name = "uploaded_images")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class UploadedImage {

    /** Made from the content, so the same photo is stored once and the photo behind an ID never changes. */
    @Id
    @Column(length = 32)
    private String id;

    @Column(nullable = false, length = 20)
    private String contentType;

    @Lob
    @Column(nullable = false, length = 16_000_000) // a MEDIUMBLOB in MySQL
    private byte[] content;
}
