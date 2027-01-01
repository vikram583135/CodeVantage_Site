package com.codewintage.backend.auth;

import com.codewintage.backend.account.*;
import java.security.SecureRandom;
import java.time.*;
import java.util.Base64;
import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountLifecycleService {
    private final AccountRepository accounts;private final JdbcTemplate jdbc;private final PasswordEncoder encoder;
    private final ObjectProvider<JavaMailSender> mail;private final SecurityAudit audit;
    private final boolean enabled;private final String from,publicUrl;
    private final SecureRandom random=new SecureRandom();
    public AccountLifecycleService(AccountRepository accounts,JdbcTemplate jdbc,PasswordEncoder encoder,ObjectProvider<JavaMailSender> mail,SecurityAudit audit,
        @Value("${app.mail.enabled:false}") boolean enabled,@Value("${app.mail.from:}") String from,@Value("${app.public-url:}") String publicUrl){
        this.accounts=accounts;this.jdbc=jdbc;this.encoder=encoder;this.mail=mail;this.audit=audit;this.enabled=enabled;this.from=from;this.publicUrl=publicUrl;
    }
    @Transactional
    public void request(String email,String purpose){
        if(!enabled)return;
        var account=accounts.findByEmail(AccountService.normalizeEmail(email)).orElse(null);
        if(account==null)return;
        account=accounts.lockById(account.getId()).orElse(null);
        if(account==null||(purpose.equals("VERIFY")&&account.isEmailVerified()))return;
        byte[] bytes=new byte[32];random.nextBytes(bytes);String raw=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String hash=AuthenticationThrottle.hash(raw);
        jdbc.update("delete from account_action_tokens where account_id=? and purpose=?",account.getId(),purpose);
        jdbc.update("insert into account_action_tokens(token_hash,account_id,purpose,expires_at) values (?,?,?,?)",hash,account.getId(),purpose,
            OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(purpose.equals("VERIFY")?1440:30));
        SimpleMailMessage message=new SimpleMailMessage();message.setFrom(from);message.setTo(account.getEmail());
        message.setSubject(purpose.equals("VERIFY")?"Verify your CodeWINtage account":"Reset your CodeWINtage password");
        String link=publicUrl.replaceAll("/+$","")+"/account-action#purpose="+purpose.toLowerCase(java.util.Locale.ROOT)+"&token="+raw;
        message.setText("Use this one-time link to "+(purpose.equals("VERIFY")?"verify your email address.":"reset your password.")+"\n"+link+"\nIf you did not request this, you can ignore this message.");
        try{var sender=mail.getIfAvailable();if(sender==null)throw new MailSendException("Mail unavailable");sender.send(message);}
        catch(MailException ex){jdbc.update("delete from account_action_tokens where token_hash=?",hash);LoggerFactory.getLogger(getClass()).warn("Account-action email delivery failed");}
    }
    private Account consume(String raw,String purpose){
        String hash=AuthenticationThrottle.hash(raw);
        var ids=jdbc.query("select account_id from account_action_tokens where token_hash=? and purpose=? and expires_at>current_timestamp",
            (r,n)->r.getObject("account_id",UUID.class),hash,purpose);
        if(ids.isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid or expired link");
        var account=accounts.lockById(ids.getFirst()).orElseThrow(()->new ResponseStatusException(HttpStatus.BAD_REQUEST));
        if(jdbc.update("delete from account_action_tokens where token_hash=? and purpose=? and expires_at>current_timestamp",hash,purpose)!=1)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid or expired link");
        return account;
    }
    @Transactional
    public void verify(String token){
        var a=consume(token,"VERIFY");UUID id=a.getId();
        a.verifyEmail();accounts.saveAndFlush(a);audit.record(id,"EMAIL_VERIFIED",null,200);
    }
    @Transactional
    public void reset(String token,String password){
        AccountService.validatePassword(password);
        var a=consume(token,"RESET");UUID id=a.getId();
        a.resetPassword(encoder.encode(password));accounts.saveAndFlush(a);
        jdbc.update("delete from account_action_tokens where account_id=? and purpose='RESET'",id);
        audit.record(id,"PASSWORD_RESET",null,200);
    }
}
