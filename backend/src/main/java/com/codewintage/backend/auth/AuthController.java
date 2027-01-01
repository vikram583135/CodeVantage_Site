package com.codewintage.backend.auth;

import com.codewintage.backend.account.AccountService;
import com.codewintage.backend.account.AccountView;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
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
    private final AuthenticationThrottle throttle;
    private final AccountLifecycleService lifecycle;
    private final SecurityAudit audit;

    public AuthController(AccountService accounts, AuthenticationManager authenticationManager,
        SecurityContextRepository securityContexts, CsrfTokenRepository csrfTokens, AuthenticationThrottle throttle, AccountLifecycleService lifecycle, SecurityAudit audit) {
        this.accounts = accounts;
        this.authenticationManager = authenticationManager;
        this.securityContexts = securityContexts;
        this.csrfTokens = csrfTokens;
        this.throttle=throttle;this.lifecycle=lifecycle;this.audit=audit;
    }

    public record RegisterRequest(@NotBlank @Size(max=120) String name,
        @NotBlank @Email @Size(max=254) String email,
        @NotBlank @Size(min=12, max=72) String password,
        @NotBlank @Size(max=16) String role, @Size(max=160) String company, @Size(max=160) String stream) {}

    public record LoginRequest(@NotBlank @Size(max=254) String email, @NotBlank @Size(max=72) String password) {}

    public record EmailRequest(@NotBlank @Email @Size(max=254) String email) {}
    public record VerifyRequest(@NotBlank @Size(min=43,max=43) String token) {}
    public record ResetRequest(@NotBlank @Size(min=43,max=43) String token,@NotBlank @Size(min=12,max=72) String password) {}
    private void limit(HttpServletRequest request,String scope,String email,int limit){
        String ip=request.getRemoteAddr();
        throttle.check(scope+":ip",ip,email==null?limit:120,900);
        if(email!=null)throttle.check(scope+":email-ip",AccountService.normalizeEmail(email)+":"+ip,limit,900);
    }

    @PostMapping("/request-verification") @ResponseStatus(HttpStatus.ACCEPTED)
    public void requestVerification(@Valid @RequestBody EmailRequest input,HttpServletRequest request){
        limit(request,"verify-mail",input.email(),4);lifecycle.request(input.email(),"VERIFY");
    }
    @PostMapping("/forgot-password") @ResponseStatus(HttpStatus.ACCEPTED)
    public void forgot(@Valid @RequestBody EmailRequest input,HttpServletRequest request){
        limit(request,"reset-mail",input.email(),4);lifecycle.request(input.email(),"RESET");
    }
    @PostMapping("/verify-email") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verify(@Valid @RequestBody VerifyRequest input,HttpServletRequest request){
        limit(request,"verify-token",null,20);lifecycle.verify(input.token());
    }
    @PostMapping("/reset-password") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@Valid @RequestBody ResetRequest input,HttpServletRequest request){
        limit(request,"reset-token",null,20);lifecycle.reset(input.token(),input.password());
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountView register(@Valid @RequestBody RegisterRequest input,HttpServletRequest request) {
        limit(request,"register",input.email(),5);
        var account=accounts.register(input.name(), input.email(), input.password(), input.role(), input.company(), input.stream());
        audit.record(account.id(),"REGISTER",null,201);
        if(!account.emailVerified())lifecycle.request(account.email(),"VERIFY");
        return account;
    }

    @PostMapping("/login")
    public AccountView login(@Valid @RequestBody LoginRequest input, HttpServletRequest request, HttpServletResponse response) {
        limit(request,"login",input.email(),10);
        if (input.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        Authentication result;
        try {
            result = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(AccountService.normalizeEmail(input.email()), input.password()));
        } catch (AuthenticationException ex) {
            audit.record(null,"LOGIN_FAILED",null,401);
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
        var account=accounts.profile(result.getName());
        audit.record(account.id(),"LOGIN_SUCCESS",null,200);
        return account;
    }

    @GetMapping("/me")
    public AccountView me(Authentication authentication) {
        return accounts.profile(authentication.getName());
    }
}
