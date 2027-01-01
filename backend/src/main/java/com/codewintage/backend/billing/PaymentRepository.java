package com.codewintage.backend.billing;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<InvoicePayment, UUID> {
    List<InvoicePayment> findByInvoiceIdInOrderByCreatedAtAsc(Collection<UUID> ids);
    List<InvoicePayment> findByInvoiceIdOrderByCreatedAtAsc(UUID id);
    boolean existsByInvoiceIdAndReference(UUID invoiceId, String reference);
}
