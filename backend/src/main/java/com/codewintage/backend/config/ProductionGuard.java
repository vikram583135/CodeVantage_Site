package com.codewintage.backend.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import java.net.URI;

@Component @Profile("production")
public class ProductionGuard implements ApplicationRunner {
    private final Environment env;
    public ProductionGuard(Environment env){this.env=env;}
    @Override public void run(ApplicationArguments args){
        String publicUrl=env.getRequiredProperty("app.public-url");
        URI url=URI.create(publicUrl);
        if(!"https".equals(url.getScheme())||url.getHost()==null||url.getUserInfo()!=null||url.getQuery()!=null||url.getFragment()!=null)
            throw new IllegalStateException("Production requires a valid HTTPS public URL");
        if(!env.getProperty("server.servlet.session.cookie.secure",Boolean.class,false)
            ||!env.getProperty("app.auth.require-verified-email",Boolean.class,false)
            ||!env.getProperty("app.mail.enabled",Boolean.class,false)
            ||!env.getProperty("app.upload.scan-required",Boolean.class,false))
            throw new IllegalStateException("Production security flags must be enabled");
        for(String property:new String[]{"spring.mail.host","app.mail.from","app.upload.scanner-host"})
            if(env.getProperty(property,"").isBlank())throw new IllegalStateException("Missing production configuration: "+property);
    }
}
