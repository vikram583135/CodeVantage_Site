package com.codewintage.backend.project;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectRequestRepository extends JpaRepository<ProjectRequest, UUID> {
    Page<ProjectRequest> findByOwnerId(UUID ownerId, Pageable page);
    Optional<ProjectRequest> findByIdAndOwnerId(UUID id, UUID ownerId);
}
