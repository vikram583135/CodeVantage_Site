package com.codewintage.backend.document;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface DocumentVersionRepository extends JpaRepository<DocumentVersion,UUID>{
    List<DocumentVersion> findBySeriesIdInOrderByRevisionDesc(Collection<UUID> ids);
    Optional<DocumentVersion> findFirstBySeriesIdOrderByRevisionDesc(UUID id);
}
