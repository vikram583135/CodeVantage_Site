package com.codewintage.backend.project;

import java.util.Optional;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActiveProjectRepository extends JpaRepository<ActiveProject, UUID> {
    Optional<ActiveProject> findByRequestId(UUID requestId);
    List<ActiveProject> findByRequestIdIn(Collection<UUID> requestIds);
    Page<ActiveProject> findByOwnerId(UUID ownerId, Pageable page);
    Optional<ActiveProject> findByIdAndOwnerId(UUID id, UUID ownerId);
}
