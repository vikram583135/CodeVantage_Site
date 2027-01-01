package com.codewintage.backend.account;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/accounts")
public class AdminAccountsController {
    private final AccountRepository accounts;
    public AdminAccountsController(AccountRepository accounts) { this.accounts = accounts; }

    @GetMapping
    public Page<AccountView> list(@RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "20") int size) {
        return accounts.findAll(PageRequest.of(Math.max(0, page), Math.max(1, Math.min(100, size)),
            Sort.by("email"))).map(AccountView::from);
    }
}
