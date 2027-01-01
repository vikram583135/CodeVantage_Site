package com.codewintage.backend.auth;

import com.codewintage.backend.account.AccountService;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class SessionVersionFilter extends OncePerRequestFilter {
    private final AccountService accounts;
    public SessionVersionFilter(AccountService accounts){this.accounts=accounts;}
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)throws ServletException,IOException{
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(auth!=null&&auth.isAuthenticated()&&!(auth instanceof AnonymousAuthenticationToken)&&!accounts.sessionIsCurrent(auth)){
            SecurityContextHolder.clearContext();var session=request.getSession(false);if(session!=null)session.invalidate();
            response.setStatus(401);return;
        }
        chain.doFilter(request,response);
    }
}
