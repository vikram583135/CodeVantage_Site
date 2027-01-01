package com.codewintage.backend.config;

import com.codewintage.backend.account.AccountService;
import com.codewintage.backend.learning.coding.JudgeSettings;
import com.codewintage.backend.learning.coding.JudgeTokenFilter;
import org.springframework.core.annotation.Order;
import com.codewintage.backend.auth.*;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

@Configuration
public class SecurityConfig {
    @Bean PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean AuthenticationManager authenticationManager(AccountService accountService, PasswordEncoder encoder) {
        var provider = new DaoAuthenticationProvider(accountService);
        provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }

    @Bean SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean CsrfTokenRepository csrfTokenRepository() {
        return new HttpSessionCsrfTokenRepository();
    }

    @Bean @Order(1)
    SecurityFilterChain judgeFilterChain(HttpSecurity http,JudgeSettings judge) throws Exception {
        return http.securityMatcher("/api/judge/**")
            .addFilterBefore(new JudgeTokenFilter(judge),AuthorizationFilter.class)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .csrf(csrf -> csrf.disable())
            .requestCache(cache -> cache.disable())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.POST,"/api/judge/claim","/api/judge/result","/api/judge/renew").permitAll()
                .requestMatchers(HttpMethod.GET,"/api/judge/health").permitAll()
                .anyRequest().denyAll())
            .build();
    }

    @Bean @Order(2)
    SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityContextRepository contexts,
                                           CsrfTokenRepository csrfTokens, AccountService accounts, SecurityAudit audit) throws Exception {
        return http
            .addFilterAfter(new SessionVersionFilter(accounts), SecurityContextHolderFilter.class)
            .addFilterAfter(new AdminAuditFilter(accounts,audit), AuthorizationFilter.class)
            .securityContext(context -> context.securityContextRepository(contexts).requireExplicitSave(true))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
            .csrf(csrf -> csrf.csrfTokenRepository(csrfTokens))
            .requestCache(cache -> cache.disable())
            .exceptionHandling(errors -> errors.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .authorizeHttpRequests(auth -> auth
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers(HttpMethod.GET, "/api/health", "/api/health/readiness", "/api/health/liveness", "/api/auth/csrf", "/api/academy/tracks", "/api/academy/tracks/*", "/api/academy/certificates/*").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login", "/api/auth/forgot-password", "/api/auth/reset-password", "/api/auth/request-verification", "/api/auth/verify-email").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/pro/**").hasRole("PRO")
                .requestMatchers("/api/nano/**").hasRole("NANO")
                .anyRequest().denyAll())
            .logout(logout -> logout.logoutUrl("/api/auth/logout")
                .invalidateHttpSession(true).deleteCookies("JSESSIONID")
                .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
            .build();
    }
}
