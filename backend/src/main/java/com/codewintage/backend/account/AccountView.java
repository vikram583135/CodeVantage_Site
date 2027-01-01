package com.codewintage.backend.account;

import java.util.Locale;
import java.util.UUID;

public record AccountView(UUID id, String name, String email, String role, String company, String stream, boolean emailVerified) {
    public static AccountView from(Account account) {
        return new AccountView(account.getId(), account.getName(), account.getEmail(),
            account.getRole().name().toLowerCase(Locale.ROOT), account.getCompany(), account.getStream(), account.isEmailVerified());
    }
}
