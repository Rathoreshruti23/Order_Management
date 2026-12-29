package com.shrunity.Itfirm.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;

import java.time.Instant;

@Entity
@Table(name = "users")
@DynamicUpdate // write only what changed, so two changes to one account at once don't undo each other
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

    /** Whether the owner of this address has shown it is theirs. Null for accounts from before this was asked. */
    private Boolean emailConfirmed;

    /** SHA-256 of the token in the latest confirmation email, or null. */
    @Column(length = 64, unique = true)
    private String confirmTokenHash;

    private Instant confirmRequestedAt;

    /** Google's ID for the Google account that can sign in here, or null. */
    @Column(unique = true)
    private String googleId;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getGoogleId() { return googleId; }
    public void setGoogleId(String googleId) { this.googleId = googleId; }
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
    public boolean isEmailConfirmed() { return Boolean.TRUE.equals(emailConfirmed); }
    public void setEmailConfirmed(boolean emailConfirmed) { this.emailConfirmed = emailConfirmed; }
    public String getConfirmTokenHash() { return confirmTokenHash; }
    public void setConfirmTokenHash(String confirmTokenHash) { this.confirmTokenHash = confirmTokenHash; }
    public Instant getConfirmRequestedAt() { return confirmRequestedAt; }
    public void setConfirmRequestedAt(Instant confirmRequestedAt) { this.confirmRequestedAt = confirmRequestedAt; }

}
