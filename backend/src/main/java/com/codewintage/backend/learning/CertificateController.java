package com.codewintage.backend.learning;

import com.codewintage.backend.learning.CertificateService.*;
import java.time.Instant;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api")
public class CertificateController {
    private final CertificateService certificates;
    public CertificateController(CertificateService certificates){this.certificates=certificates;}
    public record IssueRequest(@NotNull @AssertTrue Boolean publicConsent){}
    public record Revocation(@NotBlank @Size(max=500) String reason){}
    // Public responses intentionally omit account IDs, emails and internal revocation reasons.
    public record PublicCertificate(String code,String studentName,String trackTitle,Instant issuedAt,boolean revoked){}
    @GetMapping("/nano/learning/certificates")
    public Page<Eligibility> own(Authentication auth,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int size){return certificates.eligible(auth.getName(),page,size);}
    @PostMapping("/nano/learning/tracks/{id}/certificate") @ResponseStatus(HttpStatus.CREATED)
    public Certificate issue(Authentication auth,@PathVariable UUID id,@Valid @RequestBody IssueRequest input){return certificates.issue(auth.getName(),id);}
    @GetMapping("/academy/certificates/{code}")
    public PublicCertificate verify(@PathVariable String code){
        if(!code.matches("(?i)CWT-[a-f0-9]{32}"))throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND);
        var c=certificates.verify(code);return new PublicCertificate(c.code(),c.studentName(),c.trackTitle(),c.issuedAt(),c.revoked());
    }
    @GetMapping("/admin/learning/certificates")
    public Page<AdminCertificate> admin(@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return certificates.admin(page,size);}
    @PostMapping("/admin/learning/certificates/{id}/revoke") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(Authentication auth,@PathVariable UUID id,@Valid @RequestBody Revocation input){certificates.revoke(auth.getName(),id,input.reason());}
}
