package com.codewintage.backend.document;

import com.codewintage.backend.communication.NotificationService;
import com.codewintage.backend.account.AccountService;
import com.codewintage.backend.project.*;
import java.io.IOException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Instant;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DocumentService {
    private final DocumentSeriesRepository series;
    private final DocumentVersionRepository versions;
    private final ActiveProjectRepository projects;
    private final AccountService accounts;
    private final JdbcTemplate jdbc;
    private final NotificationService notifications;
    private final UploadScanner scanner;
    @PersistenceContext private EntityManager entityManager;
    public DocumentService(DocumentSeriesRepository series,DocumentVersionRepository versions,ActiveProjectRepository projects,AccountService accounts,JdbcTemplate jdbc,NotificationService notifications,UploadScanner scanner){
        this.series=series;this.versions=versions;this.projects=projects;this.accounts=accounts;this.jdbc=jdbc;this.notifications=notifications;this.scanner=scanner;
    }
    public record VersionView(UUID id,int revision,String filename,String mediaType,long sizeBytes,String sha256,Instant uploadedAt,Instant acknowledgedAt,String feedback){}
    public record SeriesView(UUID id,UUID projectId,UUID ownerId,String title,DocumentSeries.Kind kind,Instant createdAt,List<VersionView> versions){}
    public record Download(String filename,byte[] content){}
    private record Upload(String filename,String mediaType,byte[] bytes,String sha256){}
    private VersionView version(DocumentVersion v){return new VersionView(v.getId(),v.getRevision(),v.getFilename(),v.getMediaType(),v.getSizeBytes(),v.getSha256(),v.getUploadedAt(),v.getAcknowledgedAt(),v.getFeedback());}
    private SeriesView view(DocumentSeries d,List<DocumentVersion> files){return new SeriesView(d.getId(),d.getProjectId(),d.getOwnerId(),d.getTitle(),d.getKind(),d.getCreatedAt(),files.stream().map(this::version).toList());}
    private PageRequest page(int n,int size){return PageRequest.of(Math.max(0,n),Math.max(1,Math.min(100,size)),Sort.by(Sort.Order.desc("createdAt"),Sort.Order.desc("id")));}
    private Page<SeriesView> views(Page<DocumentSeries> result){
        if(result.isEmpty())return result.map(d->view(d,List.of()));
        var grouped=versions.findBySeriesIdInOrderByRevisionDesc(result.getContent().stream().map(DocumentSeries::getId).toList()).stream().collect(Collectors.groupingBy(DocumentVersion::getSeriesId));
        return result.map(d->view(d,grouped.getOrDefault(d.getId(),List.of())));
    }
    private Upload validate(MultipartFile f){
        if(f==null||f.isEmpty()||f.getSize()>5242880)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Choose a PDF, PNG or JPEG file up to 5 MB");
        String name=Optional.ofNullable(f.getOriginalFilename()).orElse("file").replace('\\','/');
        name=name.substring(name.lastIndexOf('/')+1).replaceAll("[\\p{Cntrl}]","_");
        if(name.isBlank()||name.length()>180)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid file name");
        try{
            byte[] b=f.getBytes();String lower=name.toLowerCase(Locale.ROOT);String type;
            if(lower.endsWith(".pdf")&&b.length>=5&&b[0]=='%'&&b[1]=='P'&&b[2]=='D'&&b[3]=='F'&&b[4]=='-')type="application/pdf";
            else if(lower.endsWith(".png")&&b.length>=8&&(b[0]&255)==137&&b[1]==80&&b[2]==78&&b[3]==71&&b[4]==13&&b[5]==10&&b[6]==26&&b[7]==10)type="image/png";
            else if((lower.endsWith(".jpg")||lower.endsWith(".jpeg"))&&b.length>=3&&(b[0]&255)==255&&(b[1]&255)==216&&(b[2]&255)==255)type="image/jpeg";
            else throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unsupported file or signature");
            scanner.scan(b);
            return new Upload(name,type,b,HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b)));
        }catch(IOException|NoSuchAlgorithmException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Could not read file");}
    }
    private VersionView save(DocumentSeries d,int revision,Upload u,String admin){
        var v=versions.saveAndFlush(new DocumentVersion(d.getId(),revision,u.filename(),u.mediaType(),u.bytes().length,u.sha256(),accounts.profile(admin).id()));
        jdbc.update("insert into project_document_files(version_id,content) values (?,?)",v.getId(),u.bytes());
        return version(v);
    }
    @Transactional
    public VersionView publish(UUID projectId,String title,DocumentSeries.Kind kind,MultipartFile file,String admin){
        var u=validate(file);
        if(title==null||title.isBlank()||title.length()>160||kind==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Document title and type required");
        var project=projects.findById(projectId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        var fileVersion=save(series.saveAndFlush(new DocumentSeries(project,title,kind)),1,u,admin);
        notifications.toUser(project.getOwnerId(),projectId,"DOCUMENT_PUBLISHED","A project document is available");
        return fileVersion;
    }
    @Transactional
    public VersionView revise(UUID id,MultipartFile file,String admin){
        var u=validate(file);var d=series.lockById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        int next=versions.findFirstBySeriesIdOrderByRevisionDesc(id).map(v->v.getRevision()+1).orElse(1);
        var fileVersion=save(d,next,u,admin);
        notifications.toUser(d.getOwnerId(),d.getProjectId(),"DOCUMENT_REVISED","A new document revision is available");
        return fileVersion;
    }
    public Page<SeriesView> own(String email,int p,int s){return views(series.findByOwnerId(accounts.profile(email).id(),page(p,s)));}
    public Page<SeriesView> all(int p,int s){return views(series.findAll(page(p,s)));}
    private DocumentSeries checkOwner(DocumentVersion v,String email){
        var d=series.findById(v.getSeriesId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        if(email!=null&&!d.getOwnerId().equals(accounts.profile(email).id()))throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return d;
    }
    @Transactional(readOnly=true)
    public Download download(UUID id,String clientEmail){
        var v=versions.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        checkOwner(v,clientEmail);
        return new Download(v.getFilename(),jdbc.queryForObject("select content from project_document_files where version_id=?",byte[].class,id));
    }
    @Transactional
    public VersionView acknowledge(UUID id,String client,String feedback){
        var initial=versions.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        checkOwner(initial,client);
        series.lockById(initial.getSeriesId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        var v=versions.findFirstBySeriesIdOrderByRevisionDesc(initial.getSeriesId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        entityManager.refresh(v);
        if(!v.getId().equals(id)||v.getAcknowledgedAt()!=null)throw new ResponseStatusException(HttpStatus.CONFLICT,"Only the unacknowledged latest revision may be acknowledged");
        v.acknowledge(feedback);
        var saved=versions.saveAndFlush(v);
        var d=series.findById(v.getSeriesId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        notifications.toAdmins(d.getProjectId(),"DOCUMENT_ACKNOWLEDGED","A client acknowledged a document",d.getOwnerId());
        return version(saved);
    }
}
