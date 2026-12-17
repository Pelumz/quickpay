package com.quickpay.invoicing;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quickpay.common.*;
import com.quickpay.common.events.EventHandler;
import com.quickpay.common.events.QpEvent;
import com.quickpay.common.events.Topics;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

@Service
public class InvoiceService implements EventHandler {
    private final InvoiceRepository invoices;
    private final ServiceClient client;
    private final Notify notify;
    private final Audit audit;
    private final String checkoutBase;
    private final ObjectMapper mapper = new ObjectMapper();

    public InvoiceService(InvoiceRepository invoices, ServiceClient client, Notify notify, Audit audit,
                          @Value("${QP_CHECKOUT_URL:http://localhost:5180}") String checkoutBase) {
        this.invoices = invoices;
        this.client = client;
        this.notify = notify;
        this.audit = audit;
        this.checkoutBase = checkoutBase.replaceAll("/$", "");
    }

    Invoice get(String ref) {
        return invoices.findByInvoiceRef(ref).orElseThrow(() -> ApiException.notFound("Invoice not found"));
    }

    Invoice own(String merchantId, String ref) {
        Invoice i = get(ref);
        if (!i.getMerchantId().equals(merchantId)) throw ApiException.notFound("Invoice not found");
        return i;
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> create(Principal p, String merchantId, Map<String, Object> b) {
        Map<String, Object> m = client.get("identity", "/internal/merchants/" + merchantId);
        String email = Maps.req(b, "customerEmail").toLowerCase();
        Map<String, Object> cust = client.post("identity", "/internal/customers/upsert",
                Map.of("merchantId", merchantId, "email", email, "name", Optional.ofNullable(Maps.str(b, "customerName")).orElse("")));
        List<Map<String, Object>> items = (List<Map<String, Object>>) b.getOrDefault("items", List.of());
        if (items.isEmpty()) throw ApiException.bad("Add at least one item");
        long subtotal = 0;
        List<Map<String, Object>> clean = new ArrayList<>();
        for (Map<String, Object> it : items) {
            long qty = Math.max(1, Maps.lng(it, "quantity", 1));
            long price = Maps.lng(it, "unitPrice", 0);
            if (price <= 0) throw ApiException.bad("Each item needs a price");
            subtotal += qty * price;
            clean.add(Map.of("description", Maps.req(it, "description"), "quantity", qty, "unitPrice", price, "amount", qty * price));
        }
        long discount = Math.max(0, Maps.lng(b, "discount", 0));
        if (discount > subtotal) throw ApiException.bad("Discount is more than the subtotal");
        boolean vat = Maps.bool(b, "applyVat");
        long vatAmt = vat ? Math.round((subtotal - discount) * 0.075) : 0;
        Invoice i = new Invoice();
        i.setInvoiceRef("INV-" + Refs.code(8));
        i.setMerchantId(merchantId);
        i.setBusinessName((String) m.get("businessName"));
        i.setCustomerId((String) cust.get("customerId"));
        i.setCustomerEmail(email);
        i.setCustomerName(Optional.ofNullable(Maps.str(b, "customerName")).orElse((String) cust.get("name")));
        try {
            i.setItemsJson(mapper.writeValueAsString(clean));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        i.setSubtotal(subtotal);
        i.setDiscount(discount);
        i.setApplyVat(vat);
        i.setVat(vatAmt);
        i.setTotal(subtotal - discount + vatAmt);
        String due = Maps.str(b, "dueDate");
        i.setDueDate(due == null || due.isBlank() ? LocalDate.now().plusDays(7) : LocalDate.parse(due));
        i.setNote(Maps.str(b, "note"));
        i.setMode(Boolean.TRUE.equals(m.get("liveEnabled")) ? "LIVE" : "TEST");
        i.setStatus("DRAFT");
        i.setCreatedAt(Instant.now());
        invoices.save(i);
        audit.log(merchantId, p, "INVOICE_CREATED", i.getInvoiceRef() + " for " + email);
        if (Maps.bool(b, "send")) return send(p, merchantId, i.getInvoiceRef());
        return view(i);
    }

    @Transactional
    public Map<String, Object> send(Principal p, String merchantId, String ref) {
        Invoice i = own(merchantId, ref);
        if (Set.of("PAID", "CANCELLED").contains(i.getStatus())) throw ApiException.bad("Invoice is " + i.getStatus().toLowerCase());
        boolean reminder = i.getSentAt() != null;
        if (!reminder) i.setStatus("SENT");
        if (reminder) i.setRemindersSent(i.getRemindersSent() + 1);
        i.setSentAt(Instant.now());
        notify.email(merchantId, i.getCustomerEmail(), reminder ? "INVOICE_REMINDER" : "INVOICE",
                (reminder ? "Reminder: " : "") + "Invoice " + i.getInvoiceRef() + " from " + i.getBusinessName(),
                "Amount due: NGN " + naira(i.getTotal()) + " by " + i.getDueDate() + ". Pay here: " + payUrl(i));
        audit.log(merchantId, p, reminder ? "INVOICE_REMINDER" : "INVOICE_SENT", i.getInvoiceRef());
        return view(i);
    }

    @Transactional
    public Map<String, Object> cancel(Principal p, String merchantId, String ref) {
        Invoice i = own(merchantId, ref);
        if ("PAID".equals(i.getStatus())) throw ApiException.bad("Paid invoices cannot be cancelled");
        i.setStatus("CANCELLED");
        audit.log(merchantId, p, "INVOICE_CANCELLED", ref);
        return view(i);
    }

    @Override
    public Set<String> topics() {
        return Set.of(Topics.INVOICE);
    }

    @Override
    @Transactional
    public void handle(QpEvent e) {
        if (!"INVOICE_PAID".equals(e.type())) return;
        Invoice i = get(Maps.req(e.data(), "invoiceRef"));
        if ("PAID".equals(i.getStatus())) return;
        i.setStatus("PAID");
        i.setPaymentRef(Maps.str(e.data(), "reference"));
        i.setPaidAt(Instant.now());
        notify.inApp(i.getMerchantId(), "INVOICE_PAID", "Invoice paid", i.getInvoiceRef() + " was paid by " + i.getCustomerEmail());
        audit.log(i.getMerchantId(), null, "INVOICE_PAID", i.getInvoiceRef() + " by payment " + i.getPaymentRef());
    }

    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void markOverdue() {
        invoices.findByStatusAndDueDateBefore("SENT", LocalDate.now(ZoneId.of("Africa/Lagos"))).forEach(i -> i.setStatus("OVERDUE"));
    }

    public List<Map<String, Object>> list(String merchantId) {
        return invoices.findByMerchantIdOrderByIdDesc(merchantId).stream().map(this::view).toList();
    }

    String payUrl(Invoice i) {
        return checkoutBase + "/invoice/" + i.getInvoiceRef();
    }

    Map<String, Object> view(Invoice i) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("invoiceRef", i.getInvoiceRef());
        v.put("merchantId", i.getMerchantId());
        v.put("businessName", i.getBusinessName());
        v.put("customerId", i.getCustomerId());
        v.put("customerEmail", i.getCustomerEmail());
        v.put("customerName", i.getCustomerName());
        try {
            v.put("items", mapper.readValue(i.getItemsJson(), new TypeReference<List<Map<String, Object>>>() {}));
        } catch (Exception e) {
            v.put("items", List.of());
        }
        v.put("subtotal", i.getSubtotal());
        v.put("discount", i.getDiscount());
        v.put("vat", i.getVat());
        v.put("total", i.getTotal());
        v.put("dueDate", i.getDueDate().toString());
        v.put("status", i.getStatus());
        v.put("note", i.getNote());
        v.put("mode", i.getMode());
        v.put("paymentRef", i.getPaymentRef());
        v.put("remindersSent", i.getRemindersSent());
        v.put("payUrl", payUrl(i));
        v.put("paidAt", i.getPaidAt() == null ? null : i.getPaidAt().toString());
        v.put("sentAt", i.getSentAt() == null ? null : i.getSentAt().toString());
        v.put("createdAt", i.getCreatedAt().toString());
        return v;
    }

    static String naira(long k) {
        return String.format("%,.2f", k / 100.0);
    }
}
