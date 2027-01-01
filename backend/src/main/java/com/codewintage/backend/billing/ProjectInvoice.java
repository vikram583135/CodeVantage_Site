package com.codewintage.backend.billing;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import com.codewintage.backend.project.ActiveProject;

@Entity
@Table(name="project_invoices")
public class ProjectInvoice {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @Column(name="project_id", nullable=false, updatable=false) private UUID projectId;
    @Column(name="owner_id", nullable=false, updatable=false) private UUID ownerId;
    @Column(name="invoice_number", nullable=false, unique=true, updatable=false, length=40) private String invoiceNumber;
    @Column(nullable=false, length=2000) private String description;
    @Column(nullable=false, precision=12, scale=2) private BigDecimal amount;
    @Column(name="paid_amount", nullable=false, precision=12, scale=2) private BigDecimal paidAmount;
    @Column(name="due_date", nullable=false) private LocalDate dueDate;
    @Column(nullable=false) private boolean issued;
    @Column(name="created_at", nullable=false, updatable=false) private Instant createdAt;
    protected ProjectInvoice() {}
    public ProjectInvoice(ActiveProject project, String description, BigDecimal amount, LocalDate dueDate) {
        this.projectId=project.getId(); this.ownerId=project.getOwnerId();
        this.invoiceNumber="CWT-"+UUID.randomUUID().toString().replace("-", "").toUpperCase(java.util.Locale.ROOT);
        this.description=description.strip(); this.amount=amount; this.paidAmount=BigDecimal.ZERO.setScale(2);
        this.dueDate=dueDate; this.issued=false; this.createdAt=Instant.now();
    }
    public void issue() { issued=true; }
    public void addPayment(BigDecimal payment) { paidAmount=paidAmount.add(payment); }
    public UUID getId() { return id; }
    public UUID getProjectId() { return projectId; }
    public UUID getOwnerId() { return ownerId; }
    public String getInvoiceNumber() { return invoiceNumber; }
    public String getDescription() { return description; }
    public BigDecimal getAmount() { return amount; }
    public BigDecimal getPaidAmount() { return paidAmount; }
    public LocalDate getDueDate() { return dueDate; }
    public boolean isIssued() { return issued; }
    public Instant getCreatedAt() { return createdAt; }
}
