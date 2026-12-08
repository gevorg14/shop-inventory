package com.georg.inventory;

import jakarta.validation.Validator;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;

@Service
public class UserService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final Validator validator;

    public UserService(UserRepository users, PasswordEncoder encoder, Validator validator) {
        this.users = users;
        this.encoder = encoder;
        this.validator = validator;
    }

    @Transactional
    public void create(Forms.UserForm form) {
        if (!validator.validate(form).isEmpty() || form.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Use a username of 3–40 letters, digits or ._- and a password of 10–64 characters (up to 72 bytes).");
        }
        if (!"ADMIN".equals(form.role()) && !"STAFF".equals(form.role())) {
            throw new IllegalArgumentException("Select a valid role.");
        }
        if (users.existsByUsername(form.username())) throw new IllegalArgumentException("This username already exists.");
        AppUser u = new AppUser();
        u.username = form.username();
        u.password = encoder.encode(form.password());
        u.role = form.role();
        users.saveAndFlush(u);
    }
}
