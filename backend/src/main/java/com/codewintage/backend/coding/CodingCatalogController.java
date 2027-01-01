package com.codewintage.backend.coding;

import com.codewintage.backend.coding.CodingCatalogService.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class CodingCatalogController {
    private final CodingCatalogService catalog;
    public CodingCatalogController(CodingCatalogService catalog){this.catalog=catalog;}
    public record Starter(@NotNull Language language,@NotNull @Size(max=32768) String starterCode){}
    public record ProblemInput(@NotBlank @Size(max=160) String title,@NotBlank @Size(max=12000) String statement,
        @NotBlank @Size(max=100) String topic,@NotNull Difficulty difficulty,
        @NotBlank @Size(max=4000) String inputFormat,@NotBlank @Size(max=4000) String outputFormat,
        @NotBlank @Size(max=4000) String constraintsText,@NotNull @Min(250) @Max(5000) Integer timeLimitMs,
        @NotNull @Min(64) @Max(512) Integer memoryLimitMb,
        @NotNull @Size(min=1,max=3) List<@NotNull @Valid Starter> languages) {
        Form form(){return new Form(title,statement,topic,difficulty,inputFormat,outputFormat,constraintsText,timeLimitMs,
                memoryLimitMb,languages.stream().map(s->new LanguageStarter(s.language(),s.starterCode())).toList());}
    }
    public record TestInput(@NotNull Boolean sample,@NotNull @Size(max=8192) String inputText,@NotNull @Size(max=8192) String expectedOutput){}
    public record DraftInput(@NotNull @Size(max=32768) String sourceCode){}

    @GetMapping("/nano/coding/problems")
    Page<ProblemSummary> student(Authentication auth,@RequestParam(required=false) Difficulty difficulty,
                                @RequestParam(required=false) String topic,
                                @RequestParam(required=false) String search,
                                @RequestParam(required=false) Boolean solved,
                                @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10")int size){
        return catalog.studentList(auth.getName(),difficulty,topic,search,solved,page,size);
    }
    @GetMapping("/nano/coding/topics")
    List<String> topics(){return catalog.topics();}
    @GetMapping("/nano/coding/problems/{id}")
    ProblemContent problem(Authentication auth,@PathVariable UUID id){return catalog.studentProblem(auth.getName(),id);}
    @GetMapping("/nano/coding/problems/{id}/drafts/{language}")
    Draft getDraft(Authentication auth,@PathVariable UUID id,@PathVariable Language language){
        return catalog.getDraft(auth.getName(),id,language);
    }
    @PostMapping("/nano/coding/problems/{id}/drafts/{language}")
    Draft saveDraft(Authentication auth,@PathVariable UUID id,@PathVariable Language language,@Valid @RequestBody DraftInput input){
        return catalog.saveDraft(auth.getName(),id,language,input.sourceCode());
    }

    @GetMapping("/admin/coding/problems")
    Page<ProblemSummary> adminList(@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int size){
        return catalog.adminList(page,size);
    }
    @GetMapping("/admin/coding/problems/{id}")
    AdminProblem adminGet(@PathVariable UUID id){return catalog.adminProblem(id);}
    @PostMapping("/admin/coding/problems") @ResponseStatus(HttpStatus.CREATED)
    AdminProblem create(@Valid @RequestBody ProblemInput input){return catalog.create(input.form());}
    @PostMapping("/admin/coding/problems/{id}")
    AdminProblem update(@PathVariable UUID id,@Valid @RequestBody ProblemInput input){return catalog.update(id,input.form());}
    @PostMapping("/admin/coding/problems/{id}/revisions") @ResponseStatus(HttpStatus.CREATED)
    AdminProblem revise(@PathVariable UUID id){return catalog.createRevision(id);}
    @PostMapping("/admin/coding/problems/{id}/tests") @ResponseStatus(HttpStatus.CREATED)
    AdminProblem test(@PathVariable UUID id,@Valid @RequestBody TestInput input){
        return catalog.addTest(id,input.sample(),input.inputText(),input.expectedOutput());
    }
    @PostMapping("/admin/coding/problems/{id}/tests/{test}/remove")
    AdminProblem removeTest(@PathVariable UUID id,@PathVariable UUID test){return catalog.removeTest(id,test);}
    @PostMapping("/admin/coding/problems/{id}/publish")
    AdminProblem publish(@PathVariable UUID id){return catalog.publish(id);}
    @PostMapping("/admin/coding/problems/{id}/archive")
    AdminProblem archive(@PathVariable UUID id){return catalog.archive(id);}
}
