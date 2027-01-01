package com.codewintage.backend.learning.coding;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import org.springframework.web.filter.OncePerRequestFilter;

/** Private worker chain only. Verify the credential before parsing request bodies. */
public final class JudgeTokenFilter extends OncePerRequestFilter {
    private final JudgeSettings judge;
    public JudgeTokenFilter(JudgeSettings judge){this.judge=judge;}

    @Override
    protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
            throws ServletException,IOException {
        response.setHeader("Cache-Control","no-store");
        if(!judge.enabled()){
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            return;
        }
        var headers=Collections.list(request.getHeaders("Authorization"));
        if(headers.size()!=1 || !judge.authenticates(headers.getFirst())){
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setHeader("WWW-Authenticate","Bearer");
            return;
        }
        chain.doFilter(request,response);
    }
}
