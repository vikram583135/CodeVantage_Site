package com.codewintage.backend.billing;

import com.codewintage.backend.account.*;
import com.codewintage.backend.project.*;
import com.codewintage.backend.billing.BillingService.InvoiceView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class BillingController {
    private final BillingService billing;
    private final ActiveProjectRepository projects;
    private final AccountRepository accounts;
    public BillingController(BillingService billing,ActiveProjectRepository projects,AccountRepository accounts) {
        this.billing=billing;this.projects=projects;this.accounts=accounts;
    }
    public record NewInvoice(@NotBlank @Size(max=2000) String description,
        @NotNull @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal amount, @NotNull @FutureOrPresent LocalDate dueDate) {}
    public record NewPayment(@NotNull @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal amount,
        @NotNull InvoicePayment.Method method,@NotNull @PastOrPresent LocalDate paymentDate,@NotBlank @Size(max=120) String reference) {}
    public record AdminInvoiceView(InvoiceView invoice,String projectTitle,AccountView owner) {}
    public record ClientInvoiceView(InvoiceView invoice,String projectTitle) {}
    @PostMapping("/admin/projects/{id}/invoices")
    @ResponseStatus(HttpStatus.CREATED)
    public InvoiceView create(@PathVariable UUID id,@Valid @RequestBody NewInvoice input) { return billing.create(id,input.description(),input.amount(),input.dueDate()); }
    @PostMapping("/admin/invoices/{id}/issue")
    public InvoiceView issue(@PathVariable UUID id) { return billing.issue(id); }
    @PostMapping("/admin/invoices/{id}/payments")
    public InvoiceView payment(Authentication auth,@PathVariable UUID id,@Valid @RequestBody NewPayment input) {
        return billing.recordPayment(id,auth.getName(),input.amount(),input.method(),input.paymentDate(),input.reference());
    }
    @GetMapping("/admin/invoices")
    public Page<AdminInvoiceView> list(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        var result=billing.all(page,size);
        var p=projects.findAllById(result.getContent().stream().map(InvoiceView::projectId).toList()).stream().collect(Collectors.toMap(ActiveProject::getId,Function.identity()));
        var a=accounts.findAllById(result.getContent().stream().map(InvoiceView::ownerId).toList()).stream().collect(Collectors.toMap(Account::getId,Function.identity()));
        return result.map(i->new AdminInvoiceView(i,p.get(i.projectId()).getTitle(),AccountView.from(a.get(i.ownerId()))));
    }
    @GetMapping("/pro/invoices")
    public Page<ClientInvoiceView> own(Authentication auth,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        var result=billing.own(auth.getName(),page,size);
        var p=projects.findAllById(result.getContent().stream().map(InvoiceView::projectId).toList()).stream().collect(Collectors.toMap(ActiveProject::getId,Function.identity()));
        return result.map(i->new ClientInvoiceView(i,p.get(i.projectId()).getTitle()));
    }
    @GetMapping("/pro/invoices/{id}")
    public InvoiceView get(Authentication auth,@PathVariable UUID id) { return billing.ownInvoice(auth.getName(),id); }
}
