package com.codewintage.backend.learning;
import com.codewintage.backend.learning.ResourceService.*;
import com.codewintage.backend.learning.OpportunityService.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api")
public class NanoSupportController {
    private final ResourceService resources;private final OpportunityService opportunities;
    public NanoSupportController(ResourceService resources,OpportunityService opportunities){this.resources=resources;this.opportunities=opportunities;}
    public record ResourceInput(UUID trackId,@NotBlank @Size(max=160)String title,@Size(max=1000)String description,@NotBlank @Size(max=2000)String url,@NotNull ResourceService.Kind kind){}
    public record Visibility(@NotNull Boolean published){}
    public record OpportunityInput(@NotBlank @Size(max=160)String title,@NotBlank @Size(max=160)String organization,@NotBlank @Size(max=3000)String description,@FutureOrPresent LocalDate deadline){}
    public record Opening(@NotNull Boolean open){}
    public record Apply(@NotBlank @Size(max=2000)String statement){}
    public record Review(@NotNull Status status,@Size(max=1000)String feedback){}
    @GetMapping("/admin/learning/resources") public Page<Resource> adminResources(@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int size){return resources.list(null,page,size);}
    @PostMapping("/admin/learning/resources") @ResponseStatus(HttpStatus.CREATED)
    public Resource resource(@Valid @RequestBody ResourceInput i){return resources.create(i.trackId(),i.title(),i.description(),i.url(),i.kind());}
    @PostMapping("/admin/learning/resources/{id}/visibility") public Resource visible(@PathVariable UUID id,@Valid @RequestBody Visibility input){return resources.visibility(id,input.published());}
    @GetMapping("/nano/learning/resources") public Page<Resource> ownResources(Authentication auth,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int size){return resources.list(auth.getName(),page,size);}
    @GetMapping("/admin/learning/opportunities") public Page<Opportunity> adminOpportunities(@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int size){return opportunities.opportunities(false,page,size);}
    @PostMapping("/admin/learning/opportunities") @ResponseStatus(HttpStatus.CREATED) public Opportunity create(@Valid @RequestBody OpportunityInput i){return opportunities.create(i.title(),i.organization(),i.description(),i.deadline());}
    @PostMapping("/admin/learning/opportunities/{id}/open") public Opportunity open(@PathVariable UUID id,@Valid @RequestBody Opening i){return opportunities.setOpen(id,i.open());}
    @GetMapping("/nano/learning/opportunities") public Page<Opportunity> available(@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int size){return opportunities.opportunities(true,page,size);}
    @PostMapping("/nano/learning/opportunities/{id}/apply") @ResponseStatus(HttpStatus.CREATED) public Application apply(Authentication auth,@PathVariable UUID id,@Valid @RequestBody Apply i){return opportunities.apply(auth.getName(),id,i.statement());}
    @GetMapping("/nano/learning/applications") public Page<Application> own(Authentication auth,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int size){return opportunities.own(auth.getName(),page,size);}
    @GetMapping("/admin/learning/applications") public Page<AdminApplication> all(@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int size){return opportunities.all(page,size);}
    @PostMapping("/admin/learning/applications/{id}/review") public Application review(@PathVariable UUID id,@Valid @RequestBody Review i){return opportunities.review(id,i.status(),i.feedback());}
}
