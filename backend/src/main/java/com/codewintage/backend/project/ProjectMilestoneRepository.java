package com.codewintage.backend.project;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectMilestoneRepository extends JpaRepository<ProjectMilestone, UUID> {
    List<ProjectMilestone> findByProjectIdInOrderByCreatedAtAsc(Collection<UUID> ids);
    List<ProjectMilestone> findByProjectIdOrderByCreatedAtAsc(UUID projectId);
    Optional<ProjectMilestone> findByIdAndProjectId(UUID id, UUID projectId);
}
