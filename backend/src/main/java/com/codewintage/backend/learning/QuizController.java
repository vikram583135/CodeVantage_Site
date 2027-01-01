package com.codewintage.backend.learning;

import com.codewintage.backend.learning.QuizService.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api")
public class QuizController {
    private final QuizService quizzes;
    public QuizController(QuizService quizzes){this.quizzes=quizzes;}
    public record NewQuiz(@NotNull UUID trackId,@NotBlank @Size(max=160) String title,@NotNull @Min(1) @Max(100) Integer passPercent){}
    public record NewQuestion(@NotBlank @Size(max=2000) String prompt,@NotNull @Size(min=4,max=4) List<@NotBlank @Size(max=300) String> options,@NotNull @Min(0) @Max(3) Integer correctIndex){}
    public record Submission(@NotNull UUID submissionId,@NotNull @Size(min=1,max=50) Map<UUID,Integer> answers){}
    @GetMapping("/admin/learning/quizzes")
    public Page<AdminQuiz> admin(@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int size){return quizzes.adminList(page,size);}
    @PostMapping("/admin/learning/quizzes") @ResponseStatus(HttpStatus.CREATED)
    public AdminQuiz create(@Valid @RequestBody NewQuiz input){return quizzes.create(input.trackId(),input.title(),input.passPercent());}
    @PostMapping("/admin/learning/quizzes/{id}/questions") @ResponseStatus(HttpStatus.CREATED)
    public AdminQuiz question(@PathVariable UUID id,@Valid @RequestBody NewQuestion input){return quizzes.addQuestion(id,input.prompt(),input.options(),input.correctIndex());}
    @PostMapping("/admin/learning/quizzes/{id}/publish")
    public AdminQuiz publish(@PathVariable UUID id){return quizzes.publish(id);}
    @GetMapping("/nano/learning/quizzes")
    public Page<StudentSummary> student(Authentication auth,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int size){return quizzes.studentList(auth.getName(),page,size);}
    @GetMapping("/nano/learning/quizzes/{id}")
    public StudentQuiz quiz(Authentication auth,@PathVariable UUID id){return quizzes.studentQuiz(auth.getName(),id);}
    @PostMapping("/nano/learning/quizzes/{id}/attempts") @ResponseStatus(HttpStatus.CREATED)
    public Attempt submit(Authentication auth,@PathVariable UUID id,@Valid @RequestBody Submission input){return quizzes.submit(auth.getName(),id,input.submissionId(),input.answers());}
}
