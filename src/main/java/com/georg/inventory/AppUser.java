package com.georg.inventory;

import jakarta.persistence.*;

@Entity
@Table(name = "app_users")
public class AppUser {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(nullable = false, unique = true, length = 40)
    String username;
    @Column(nullable = false, length = 100)
    String password;
    @Column(nullable = false, length = 10)
    String role;

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getRole() { return role; }
}
