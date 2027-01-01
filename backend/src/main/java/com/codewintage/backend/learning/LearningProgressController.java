package com.codewintage.backend.learning;
import com.codewintage.backend.learning.LearningProgressService.*;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api")
public class LearningProgressController {
    private final LearningProgressService progress;
    public LearningProgressController(LearningProgressService progress){this.progress=progress;}
    @GetMapping("/nano/learning/progress")
    public Page<Enrollment> own(Authentication auth,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int size){return progress.enrolled(auth.getName(),page,size);}
    @PostMapping("/nano/learning/lessons/{id}/complete")
    public Progress complete(Authentication auth,@PathVariable UUID id){return progress.complete(auth.getName(),id);}
    @PostMapping("/nano/learning/lessons/{id}/engagement")
    public Engagement signal(Authentication auth,@PathVariable UUID id){return progress.signal(auth.getName(),id);}
    @GetMapping("/admin/learning/progress")
    public Page<AdminProgress> all(@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return progress.admin(page,size);}
}
