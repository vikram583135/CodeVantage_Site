package com.codewintage.backend.billing;

import com.codewintage.backend.communication.NotificationService;

import com.codewintage.backend.account.*;
import com.codewintage.backend.project.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BillingService {
    private final InvoiceRepository invoices;
    private final PaymentRepository payments;
    private final ActiveProjectRepository projects;
    private final AccountService accounts;
    private final NotificationService notifications;

    public BillingService(InvoiceRepository invoices, PaymentRepository payments, ActiveProjectRepository projects, AccountService accounts, NotificationService notifications) {
        this.invoices=invoices; this.payments=payments; this.projects=projects; this.accounts=accounts;this.notifications=notifications;
    }
    public record PaymentView(UUID id, BigDecimal amount, InvoicePayment.Method method, LocalDate paymentDate, String reference) {}
    public record InvoiceView(UUID id, UUID projectId, UUID ownerId, String invoiceNumber, String description, BigDecimal amount,
        BigDecimal paidAmount, BigDecimal balance, LocalDate dueDate, String status, Instant createdAt, List<PaymentView> payments) {}
    private InvoiceView view(ProjectInvoice i, List<InvoicePayment> p) {
        var balance=i.getAmount().subtract(i.getPaidAmount());
        String status=!i.isIssued() ? "DRAFT" : balance.signum()==0 ? "PAID" :
            i.getDueDate().isBefore(LocalDate.now(ZoneId.of("Asia/Kolkata"))) ? "OVERDUE" :
            i.getPaidAmount().signum()>0 ? "PARTIAL" : "ISSUED";
        return new InvoiceView(i.getId(),i.getProjectId(),i.getOwnerId(),i.getInvoiceNumber(),i.getDescription(),i.getAmount(),
            i.getPaidAmount(),balance,i.getDueDate(),status,i.getCreatedAt(),p.stream().map(x -> new PaymentView(x.getId(),x.getAmount(),
            x.getMethod(),x.getPaymentDate(),x.getReference())).toList());
    }
    private PageRequest pagination(int n,int size) {
        return PageRequest.of(Math.max(0,n),Math.max(1,Math.min(100,size)),Sort.by(Sort.Order.desc("createdAt"),Sort.Order.desc("id")));
    }
    private Page<InvoiceView> views(Page<ProjectInvoice> result) {
        if(result.isEmpty()) return result.map(i->view(i,List.of()));
        var grouped=payments.findByInvoiceIdInOrderByCreatedAtAsc(result.getContent().stream().map(ProjectInvoice::getId).toList())
            .stream().collect(Collectors.groupingBy(InvoicePayment::getInvoiceId));
        return result.map(i->view(i,grouped.getOrDefault(i.getId(),List.of())));
    }
    public InvoiceView create(UUID projectId,String description,BigDecimal amount,LocalDate dueDate) {
        var project=projects.findById(projectId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        return view(invoices.saveAndFlush(new ProjectInvoice(project,description,amount.setScale(2),dueDate)),List.of());
    }
    @Transactional
    public InvoiceView issue(UUID id) {
        var invoice=invoices.lockById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        if(invoice.isIssued()) throw new ResponseStatusException(HttpStatus.CONFLICT,"Already issued");
        invoice.issue();
        var saved=invoices.saveAndFlush(invoice);
        notifications.toUser(saved.getOwnerId(),saved.getProjectId(),"INVOICE_ISSUED","A project invoice has been issued");
        return view(saved,List.of());
    }
    @Transactional
    public InvoiceView recordPayment(UUID id,String adminEmail,BigDecimal amount,InvoicePayment.Method method,LocalDate paymentDate,String reference) {
        var invoice=invoices.lockById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        if(!invoice.isIssued()) throw new ResponseStatusException(HttpStatus.CONFLICT,"Issue invoice first");
        if(payments.existsByInvoiceIdAndReference(id,reference.strip()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Payment reference already recorded");
        if(amount.compareTo(invoice.getAmount().subtract(invoice.getPaidAmount()))>0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Payment exceeds unpaid balance");
        payments.saveAndFlush(new InvoicePayment(id,accounts.profile(adminEmail).id(),amount.setScale(2),method,paymentDate,reference));
        invoice.addPayment(amount.setScale(2));
        var saved=invoices.saveAndFlush(invoice);
        notifications.toUser(saved.getOwnerId(),saved.getProjectId(),"PAYMENT_RECORDED","A payment was recorded on your invoice");
        return view(saved,payments.findByInvoiceIdOrderByCreatedAtAsc(id));
    }
    public Page<InvoiceView> all(int page,int size) { return views(invoices.findAll(pagination(page,size))); }
    public Page<InvoiceView> own(String email,int page,int size) {
        return views(invoices.findByOwnerIdAndIssuedTrue(accounts.profile(email).id(),pagination(page,size)));
    }
    public InvoiceView ownInvoice(String email,UUID id) {
        var invoice=invoices.findByIdAndOwnerIdAndIssuedTrue(id,accounts.profile(email).id())
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        return view(invoice,payments.findByInvoiceIdOrderByCreatedAtAsc(id));
    }
}
