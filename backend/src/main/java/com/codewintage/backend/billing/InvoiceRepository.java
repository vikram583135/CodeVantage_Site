package com.codewintage.backend.billing;

import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface InvoiceRepository extends JpaRepository<ProjectInvoice, UUID> {
    Page<ProjectInvoice> findByOwnerIdAndIssuedTrue(UUID ownerId, Pageable page);
    Optional<ProjectInvoice> findByIdAndOwnerIdAndIssuedTrue(UUID id, UUID ownerId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from ProjectInvoice i where i.id = :id")
    Optional<ProjectInvoice> lockById(@Param("id") UUID id);
}
