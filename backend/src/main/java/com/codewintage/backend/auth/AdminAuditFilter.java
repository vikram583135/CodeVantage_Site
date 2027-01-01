package com.codewintage.backend.auth;

import com.codewintage.backend.account.AccountService;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class AdminAuditFilter extends OncePerRequestFilter {
    private final AccountService accounts;private final SecurityAudit audit;
    public AdminAuditFilter(AccountService accounts,SecurityAudit audit){this.accounts=accounts;this.audit=audit;}
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)throws ServletException,IOException{
        var auth=SecurityContextHolder.getContext().getAuthentication();
        boolean tracked=auth!=null&&request.getRequestURI().startsWith("/api/admin/")&&!request.getMethod().equals("GET")
            &&auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_ADMIN"));
        try{chain.doFilter(request,response);}finally{
            if(tracked){
                try{
                    String path=request.getRequestURI();
                    audit.record(accounts.profile(auth.getName()).id(),"ADMIN_MUTATION",path.substring(0,Math.min(240,path.length())),response.getStatus());
                }catch(RuntimeException ex){org.slf4j.LoggerFactory.getLogger(getClass()).error("Could not record admin mutation audit event");}
            }
        }
    }
}
