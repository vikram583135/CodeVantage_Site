package com.codewintage.backend.document;
import java.util.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
public interface DocumentSeriesRepository extends JpaRepository<DocumentSeries,UUID>{
    Page<DocumentSeries> findByOwnerId(UUID ownerId,Pageable page);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DocumentSeries d where d.id=:id")
    Optional<DocumentSeries> lockById(@Param("id") UUID id);
}
