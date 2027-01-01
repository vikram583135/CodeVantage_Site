package com.codewintage.backend.account;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "accounts")
public class Account {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(nullable = false, length = 120)
    private String name;
    @Column(nullable = false, unique = true, length = 254)
    private String email;
    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Role role;
    @Column(length = 160)
    private String company;
    @Column(length = 160)
    private String stream;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name="email_verified", nullable=false) private boolean emailVerified;
    @Column(name="credential_version", nullable=false) private long credentialVersion;

    protected Account() {}

    public Account(String name, String email, String passwordHash, Role role, String company, String stream) {
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.company = company;
        this.stream = stream;
        this.createdAt = Instant.now();
    }

    public boolean isEmailVerified(){return emailVerified;}
    public long getCredentialVersion(){return credentialVersion;}
    public void verifyEmail(){emailVerified=true;}
    public void resetPassword(String hash){passwordHash=hash;credentialVersion++;}
    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public String getCompany() { return company; }
    public String getStream() { return stream; }
}
