package com.codewintage.backend.learning.coding;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;
import com.codewintage.backend.learning.coding.CodingSubmissionService.*;

@RestController
@RequestMapping("/api/judge")
public class JudgeWorkerController {
    private final CodingSubmissionService coding;
    public JudgeWorkerController(CodingSubmissionService coding){this.coding=coding;}

    public record ClaimRequest(@NotBlank @Pattern(regexp="[A-Za-z0-9._-]{1,80}") String workerId,
        @NotEmpty @Size(max=3) List<@NotBlank @Size(max=10) String> languages){}
    public record RenewRequest(@NotNull UUID submissionId,@NotNull UUID leaseToken,Phase phase){}
    public record ResultRequest(@NotNull UUID submissionId,@NotNull UUID leaseToken,@NotNull Verdict verdict,
        @NotNull @Min(0) @Max(40) Integer passedTests,@Min(0) @Max(600000) Long runtimeMs,
        @Min(0) @Max(2097152) Long memoryKb){}

    // The dedicated stateless worker filter chain verifies the bearer credential before JSON parsing.
    @GetMapping("/health")
    public JudgeReady health(){return coding.workerHealth();}

    @PostMapping("/claim")
    public Claim claim(@Valid @RequestBody ClaimRequest request){return coding.claim(request.workerId(),request.languages());}

    @PostMapping("/renew")
    public Renewal renew(@Valid @RequestBody RenewRequest request){return coding.renew(request.submissionId(),request.leaseToken(),request.phase());}

    @PostMapping("/result")
    public Result result(@Valid @RequestBody ResultRequest request){
        return coding.result(request.submissionId(),request.leaseToken(),request.verdict(),request.passedTests(),request.runtimeMs(),request.memoryKb());
    }
}
