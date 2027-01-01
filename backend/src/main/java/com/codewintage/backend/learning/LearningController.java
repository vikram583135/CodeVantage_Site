package com.codewintage.backend.learning;

import com.codewintage.backend.learning.LearningService.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api")
public class LearningController {
    private final LearningService learning;
    public LearningController(LearningService learning){this.learning=learning;}
    public record TrackInput(@NotBlank @Size(max=160) String title,@NotBlank @Size(max=2000) String description,@NotBlank @Size(max=80) String category,@NotNull Level level){}
    public record ArchiveInput(@NotNull Boolean archived){}
    public record ModuleInput(@NotBlank @Size(max=160) String title,@Size(max=1000) String description){}
    public record LessonInput(@NotBlank @Size(max=160) String title,@NotBlank @Size(max=20000) String body,Format format,@Size(max=2048) String videoUrl,@Min(1) @Max(14400) Integer durationSeconds){}
    @GetMapping("/academy/tracks")
    public Page<Track> catalog(@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int size){return learning.list(true,page,size);}
    @GetMapping("/academy/tracks/{id}")
    public Track publicTrack(@PathVariable UUID id){return learning.publicTrack(id);}
    @GetMapping("/admin/learning/tracks")
    public Page<Track> admin(@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int size){return learning.list(false,page,size);}
    @PostMapping("/admin/learning/tracks") @ResponseStatus(HttpStatus.CREATED)
    public Track create(@Valid @RequestBody TrackInput input){return learning.create(input.title(),input.description(),input.category(),input.level());}
    @PostMapping("/admin/learning/tracks/{id}/update")
    public Track update(@PathVariable UUID id,@Valid @RequestBody TrackInput input){return learning.updateDraft(id,input.title(),input.description(),input.category(),input.level());}
    @PostMapping("/admin/learning/tracks/{id}/archive")
    public Track archive(@PathVariable UUID id,@Valid @RequestBody ArchiveInput input){return learning.archive(id,input.archived());}
    @PostMapping("/admin/learning/tracks/{id}/modules") @ResponseStatus(HttpStatus.CREATED)
    public Track module(@PathVariable UUID id,@Valid @RequestBody ModuleInput input){return learning.addModule(id,input.title(),input.description());}
    @PostMapping("/admin/learning/tracks/{id}/modules/{moduleId}/lessons") @ResponseStatus(HttpStatus.CREATED)
    public Track lesson(@PathVariable UUID id,@PathVariable UUID moduleId,@Valid @RequestBody LessonInput input){return learning.addLesson(id,moduleId,input.title(),input.body(),input.format(),input.videoUrl(),input.durationSeconds());}
    @PostMapping("/admin/learning/tracks/{id}/publish")
    public Track publish(@PathVariable UUID id){return learning.publish(id);}
    @GetMapping("/admin/learning/lessons/{id}")
    public Lesson adminLesson(@PathVariable UUID id){return learning.lessonForAdmin(id);}
    @PostMapping("/nano/learning/tracks/{id}/enroll")
    public Track enroll(Authentication auth,@PathVariable UUID id){return learning.enroll(auth.getName(),id);}
    @GetMapping("/nano/learning/tracks")
    public Page<Track> enrolled(Authentication auth,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int size){return learning.enrolled(auth.getName(),page,size);}
    @GetMapping("/nano/learning/lessons/{id}")
    public Lesson lesson(Authentication auth,@PathVariable UUID id){return learning.lessonForStudent(auth.getName(),id);}
}
