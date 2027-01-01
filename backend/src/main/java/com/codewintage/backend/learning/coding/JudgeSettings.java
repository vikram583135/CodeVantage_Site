package com.codewintage.backend.learning.coding;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Component @EnableScheduling
public final class JudgeSettings {
    private final boolean enabled;
    private final byte[] authorization;
    private final String runtimeVersion;

    public JudgeSettings(@Value("${app.judge.enabled:false}") boolean enabled,
                         @Value("${app.judge.isolation-verified:false}") boolean isolationVerified,
                         @Value("${app.judge.worker-token:}") String token,
                         @Value("${app.judge.runtime-version:java25-v1}") String runtimeVersion) {
        // Source execution must never become available merely because the UI was deployed.
        // Both explicit operator gates, a nontrivial worker credential, and a runtime identity are required.
        this.enabled=enabled && isolationVerified && token.length()>=32 && token.length()<=512
            && token.matches("[A-Za-z0-9_./+=-]+") && runtimeVersion.matches("[A-Za-z0-9._:-]{1,100}");
        this.authorization=("Bearer "+token).getBytes(StandardCharsets.UTF_8);
        this.runtimeVersion=runtimeVersion;
    }

    public boolean enabled(){return enabled;}
    public List<String> languages(){return enabled?List.of("JAVA"):List.of();}
    public String runtimeVersion(){return runtimeVersion;}
    public boolean authenticates(String header){
        return enabled && header!=null && header.length()<=520
            && MessageDigest.isEqual(authorization,header.getBytes(StandardCharsets.UTF_8));
    }
    public void requireEnabled(){
        if(!enabled)throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Code judging is not available");
    }
}
