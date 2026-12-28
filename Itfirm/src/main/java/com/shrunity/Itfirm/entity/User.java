package com.shrunity.Itfirm.entity;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String fullName; // null for accounts created before names were collected

    @Column(unique = true, nullable = false)
    private String email;

    @Column(nullable = false)
    private String password; // BCrypt hash

    @Enumerated(EnumType.STRING)
    private Role role; // e.g. ROLE_USER, ROLE_ADMIN

    private boolean enabled = true;

    /** SHA-256 of the latest password reset token, or null. The token itself is only ever in the email. */
    @Column(length = 64, unique = true)
    private String resetTokenHash;

    private Instant resetRequestedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getResetTokenHash() { return resetTokenHash; }
    public void setResetTokenHash(String resetTokenHash) { this.resetTokenHash = resetTokenHash; }
    public Instant getResetRequestedAt() { return resetRequestedAt; }
    public void setResetRequestedAt(Instant resetRequestedAt) { this.resetRequestedAt = resetRequestedAt; }

}
