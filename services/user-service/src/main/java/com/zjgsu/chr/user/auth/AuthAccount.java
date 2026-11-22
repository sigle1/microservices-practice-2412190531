package com.zjgsu.chr.user.auth;

import jakarta.persistence.*;

@Entity
@Table(name = "auth_accounts")
public class AuthAccount {
    @Id private String username;
    @Column(nullable = false) private String passwordHash;
    @Column(nullable = false) private String role;
    protected AuthAccount() {}
    AuthAccount(String username, String passwordHash, String role) { this.username = username; this.passwordHash = passwordHash; this.role = role; }
    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
    public String getRole() { return role; }
}
