package com.codewintage.backend.account;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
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
    private final boolean requireVerified;

    public AccountService(AccountRepository accounts, PasswordEncoder encoder, @Value("${app.auth.require-verified-email:false}") boolean requireVerified) {
        this.accounts = accounts;
        this.encoder = encoder;
        this.requireVerified = requireVerified;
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

    public static void validatePassword(String password) {
        if(password==null||password.length()<12||password.getBytes(StandardCharsets.UTF_8).length>72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Password must be at least 12 characters and no more than 72 UTF-8 bytes");
    }
    public Account create(String name, String email, String password, Role role, String company, String stream) {
        validatePassword(password);
        String normalized = normalizeEmail(email);
        if (accounts.findByEmail(normalized).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Account already exists");
        }
        try {
            var account=new Account(name.strip(), normalized, encoder.encode(password), role, company, stream);
            if(!requireVerified||role==Role.ADMIN)account.verifyEmail();
            return accounts.saveAndFlush(account);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Account could not be created");
        }
    }

    public AccountView profile(String email) {
        return accounts.findByEmail(normalizeEmail(email)).map(AccountView::from)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    public boolean sessionIsCurrent(Authentication auth) {
        var account=accounts.findByEmail(normalizeEmail(auth.getName())).orElse(null);
        if(account==null||(requireVerified&&!account.isEmailVerified()))return false;
        return auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("CREDENTIAL_VERSION_"+account.getCredentialVersion()))
            &&auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_"+account.getRole().name()));
    }
    @Override
    public UserDetails loadUserByUsername(String email) {
        Account account = accounts.findByEmail(normalizeEmail(email))
            .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
        return User.withUsername(account.getEmail()).password(account.getPasswordHash())
            .authorities("ROLE_"+account.getRole().name(),"CREDENTIAL_VERSION_"+account.getCredentialVersion())
            .disabled(requireVerified&&!account.isEmailVerified()).build();
    }
}
