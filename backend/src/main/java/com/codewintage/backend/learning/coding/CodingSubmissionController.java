package com.codewintage.backend.learning.coding;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import com.codewintage.backend.learning.coding.CodingSubmissionService.*;

@RestController
public class CodingSubmissionController {
    private final CodingSubmissionService coding;
    public CodingSubmissionController(CodingSubmissionService coding){this.coding=coding;}

    public record Submit(@NotNull UUID versionId,@NotBlank @Size(max=10) String language,
                         @NotBlank @Size(max=32768) String source,@NotNull UUID requestId){}

    @GetMapping("/api/nano/coding/config")
    public Configuration configuration(){return coding.configuration();}

    @PostMapping("/api/nano/coding/submissions") @ResponseStatus(HttpStatus.CREATED)
    public Submission submit(Authentication auth,@Valid @RequestBody Submit request){
        return coding.submit(auth.getName(),request.versionId(),request.language(),request.source(),request.requestId());
    }

    @GetMapping("/api/nano/coding/submissions")
    public Page<Submission> history(Authentication auth,@RequestParam UUID versionId,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){
        return coding.history(auth.getName(),versionId,page,size);
    }

    @GetMapping("/api/nano/coding/submissions/{id}")
    public SubmissionDetail detail(Authentication auth,@PathVariable UUID id){
        return coding.detail(auth.getName(),id);
    }

    @GetMapping("/api/admin/coding/queue")
    public QueueStatus queueStatus(){return coding.queueStatus();}
}
