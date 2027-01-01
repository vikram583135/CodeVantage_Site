package com.codewintage.backend.auth;

import com.codewintage.backend.account.AccountService;
import com.codewintage.backend.account.AccountView;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AccountService accounts;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContexts;
    private final CsrfTokenRepository csrfTokens;

    public AuthController(AccountService accounts, AuthenticationManager authenticationManager,
        SecurityContextRepository securityContexts, CsrfTokenRepository csrfTokens) {
        this.accounts = accounts;
        this.authenticationManager = authenticationManager;
        this.securityContexts = securityContexts;
        this.csrfTokens = csrfTokens;
    }

    public record RegisterRequest(@NotBlank @Size(max=120) String name,
        @NotBlank @Email @Size(max=254) String email,
        @NotBlank @Size(min=12, max=72) String password,
        @NotBlank @Size(max=16) String role, @Size(max=160) String company, @Size(max=160) String stream) {}

    public record LoginRequest(@NotBlank @Size(max=254) String email, @NotBlank @Size(max=72) String password) {}

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountView register(@Valid @RequestBody RegisterRequest input) {
        return accounts.register(input.name(), input.email(), input.password(), input.role(), input.company(), input.stream());
    }

    @PostMapping("/login")
    public AccountView login(@Valid @RequestBody LoginRequest input, HttpServletRequest request, HttpServletResponse response) {
        if (input.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        Authentication result;
        try {
            result = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(AccountService.normalizeEmail(input.email()), input.password()));
        } catch (AuthenticationException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        // The CSRF handshake creates a session; rotate its ID after successful login.
        request.getSession(true);
        request.changeSessionId();
        csrfTokens.saveToken(null, request, response);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(result);
        SecurityContextHolder.setContext(context);
        securityContexts.saveContext(context, request, response);
        return accounts.profile(result.getName());
    }

    @GetMapping("/me")
    public AccountView me(Authentication authentication) {
        return accounts.profile(authentication.getName());
    }
}
