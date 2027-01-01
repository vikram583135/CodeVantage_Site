package com.codewintage.backend.account;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
@Profile("bootstrap-admin")
public class AdminBootstrap implements ApplicationRunner {
    private final AccountRepository accounts;
    private final AccountService service;
    private final Environment environment;

    public AdminBootstrap(AccountRepository accounts, AccountService service, Environment environment) {
        this.accounts = accounts;
        this.service = service;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        String email = AccountService.normalizeEmail(environment.getRequiredProperty("ADMIN_EMAIL"));
        String password = environment.getRequiredProperty("ADMIN_PASSWORD");
        if (email.length() > 254 || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException("Invalid ADMIN_EMAIL");
        }
        var existing = accounts.findByEmail(email);
        if (existing.isPresent()) {
            if (existing.get().getRole() != Role.ADMIN) {
                throw new IllegalStateException("That email already belongs to a non-admin account");
            }
            org.slf4j.LoggerFactory.getLogger(getClass()).info("Administrator bootstrap checked: existing admin retained");
            return;
        }
        service.create("CodeWINtage Admin", email, password, Role.ADMIN, null, null);
        org.slf4j.LoggerFactory.getLogger(getClass()).info("Administrator bootstrap completed");
    }
}
