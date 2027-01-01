package com.codewintage.backend.auth;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthenticationThrottle {
    private final JdbcTemplate jdbc;
    public AuthenticationThrottle(JdbcTemplate jdbc){this.jdbc=jdbc;}
    public static String hash(String input){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8)));}
        catch(java.security.NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}
    }
    public void check(String scope,String key,int limit,long seconds){
        long bucket=Instant.now().getEpochSecond()/seconds*seconds;
        var n=jdbc.queryForObject("insert into auth_throttle(key_hash,bucket_start,attempts) values (?,?,1) on conflict(key_hash,bucket_start) do update set attempts=least(auth_throttle.attempts+1,2147483646) returning attempts",
            Integer.class,hash(scope+":"+key),bucket);
        if(n!=null&&n>limit)throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Too many attempts; try again later");
    }
}
