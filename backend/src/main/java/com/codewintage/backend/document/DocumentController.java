package com.codewintage.backend.document;
import com.codewintage.backend.document.DocumentService.*;
import com.codewintage.backend.account.*;
import com.codewintage.backend.project.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController @RequestMapping("/api")
public class DocumentController {
    private final DocumentService documents;private final ActiveProjectRepository projects;
    public DocumentController(DocumentService documents,ActiveProjectRepository projects){this.documents=documents;this.projects=projects;}
    public record Entry(SeriesView document,String projectTitle){}
    public record Acknowledgement(@Size(max=1000) String feedback){}
    private Page<Entry> withProjects(Page<SeriesView> p){
        var names=projects.findAllById(p.getContent().stream().map(SeriesView::projectId).toList()).stream().collect(Collectors.toMap(ActiveProject::getId,Function.identity()));
        return p.map(d->new Entry(d,names.get(d.projectId()).getTitle()));
    }
    @GetMapping("/pro/documents")
    public Page<Entry> own(Authentication auth,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return withProjects(documents.own(auth.getName(),page,size));}
    @GetMapping("/admin/documents")
    public Page<Entry> all(@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return withProjects(documents.all(page,size));}
    @PostMapping(value="/admin/projects/{id}/documents",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @ResponseStatus(HttpStatus.CREATED)
    public VersionView publish(Authentication auth,@PathVariable UUID id,@RequestParam String title,@RequestParam DocumentSeries.Kind kind,@RequestPart MultipartFile file){return documents.publish(id,title,kind,file,auth.getName());}
    @PostMapping(value="/admin/documents/{id}/revisions",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @ResponseStatus(HttpStatus.CREATED)
    public VersionView revise(Authentication auth,@PathVariable UUID id,@RequestPart MultipartFile file){return documents.revise(id,file,auth.getName());}
    private ResponseEntity<byte[]> attachment(Download d){
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
            .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(d.filename(),StandardCharsets.UTF_8).build().toString())
            .header("X-Content-Type-Options","nosniff").cacheControl(CacheControl.noStore()).body(d.content());
    }
    @GetMapping("/pro/documents/{id}/download")
    public ResponseEntity<byte[]> clientDownload(Authentication auth,@PathVariable UUID id){return attachment(documents.download(id,auth.getName()));}
    @GetMapping("/admin/documents/{id}/download")
    public ResponseEntity<byte[]> adminDownload(@PathVariable UUID id){return attachment(documents.download(id,null));}
    @PostMapping("/pro/documents/{id}/acknowledge")
    public VersionView acknowledge(Authentication auth,@PathVariable UUID id,@Valid @RequestBody Acknowledgement input){return documents.acknowledge(id,auth.getName(),input.feedback());}
}
