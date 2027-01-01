package com.codewintage.backend.account;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountService implements UserDetailsService {
    private final AccountRepository accounts;
    private final PasswordEncoder encoder;

    public AccountService(AccountRepository accounts, PasswordEncoder encoder) {
        this.accounts = accounts;
        this.encoder = encoder;
    }

    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    public AccountView register(String name, String email, String password, String role, String company, String stream) {
        Role accountRole = switch (role.toLowerCase(Locale.ROOT)) {
            case "nano" -> Role.NANO;
            case "pro" -> Role.PRO;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose nano or pro");
        };
        if (accountRole == Role.PRO && (company == null || company.isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Company is required for Pro accounts");
        }
        return AccountView.from(create(name, email, password, accountRole,
            accountRole == Role.PRO ? company.strip() : null,
            accountRole == Role.NANO && stream != null ? stream.strip() : null));
    }

    public Account create(String name, String email, String password, Role role, String company, String stream) {
        if (password.length() < 12 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at least 12 characters and no more than 72 UTF-8 bytes");
        }
        String normalized = normalizeEmail(email);
        if (accounts.findByEmail(normalized).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Account already exists");
        }
        try {
            return accounts.saveAndFlush(new Account(name.strip(), normalized, encoder.encode(password), role, company, stream));
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Account could not be created");
        }
    }

    public AccountView profile(String email) {
        return accounts.findByEmail(normalizeEmail(email)).map(AccountView::from)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        Account account = accounts.findByEmail(normalizeEmail(email))
            .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
        return User.withUsername(account.getEmail()).password(account.getPasswordHash())
            .roles(account.getRole().name()).build();
    }
}
