package com.codewintage.backend.billing;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name="invoice_payments")
public class InvoicePayment {
    public enum Method { UPI, BANK_TRANSFER, CASH, OTHER }
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @Column(name="invoice_id", nullable=false, updatable=false) private UUID invoiceId;
    @Column(name="recorded_by", nullable=false, updatable=false) private UUID recordedBy;
    @Column(nullable=false, precision=12, scale=2) private BigDecimal amount;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=20) private Method method;
    @Column(name="payment_date", nullable=false) private LocalDate paymentDate;
    @Column(nullable=false, length=120) private String reference;
    @Column(name="created_at", nullable=false, updatable=false) private Instant createdAt;
    protected InvoicePayment() {}
    public InvoicePayment(UUID invoiceId, UUID recordedBy, BigDecimal amount, Method method, LocalDate paymentDate, String reference) {
        this.invoiceId=invoiceId; this.recordedBy=recordedBy; this.amount=amount; this.method=method;
        this.paymentDate=paymentDate; this.reference=reference.strip(); this.createdAt=Instant.now();
    }
    public UUID getId() { return id; }
    public UUID getInvoiceId() { return invoiceId; }
    public BigDecimal getAmount() { return amount; }
    public Method getMethod() { return method; }
    public LocalDate getPaymentDate() { return paymentDate; }
    public String getReference() { return reference; }
}
