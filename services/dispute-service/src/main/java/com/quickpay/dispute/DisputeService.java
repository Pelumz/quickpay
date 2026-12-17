package com.quickpay.dispute;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quickpay.common.*;
import com.quickpay.common.events.EventBus;
import com.quickpay.common.events.Topics;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class DisputeService {
    private static final List<String> CLOSED = List.of("RESOLVED_MERCHANT_WON", "RESOLVED_CUSTOMER_WON");
    private final DisputeRepository disputes;
    private final EvidenceRepository evidence;
    private final TicketRepository tickets;
    private final ServiceClient client;
    private final EventBus bus;
    private final Notify notify;
    private final Audit audit;
    private final String adminEmail;
    private final ObjectMapper mapper = new ObjectMapper();

    public DisputeService(DisputeRepository disputes, EvidenceRepository evidence, TicketRepository tickets, ServiceClient client,
                          EventBus bus, Notify notify, Audit audit, @Value("${QP_ADMIN_EMAIL:admin@quickpay.demo}") String adminEmail) {
        this.disputes = disputes;
        this.evidence = evidence;
        this.tickets = tickets;
        this.client = client;
        this.bus = bus;
        this.notify = notify;
        this.audit = audit;
        this.adminEmail = adminEmail;
    }

    Dispute get(String ref) {
        return disputes.findByDisputeRef(ref).orElseThrow(() -> ApiException.notFound("Dispute not found"));
    }

    /** Raised by QuickPay ops (e.g. a bank chargeback) or by the customer from their receipt. */
    @Transactional
    public Map<String, Object> raise(Principal actor, Map<String, Object> b, boolean byCustomer) {
        String txRef = Maps.req(b, "transactionRef");
        Map<String, Object> t = client.get("payment", "/internal/transactions/by-ref/" + txRef);
        if (byCustomer && !Maps.req(b, "email").equalsIgnoreCase(String.valueOf(t.get("customerEmail"))))
            throw ApiException.forbidden("Email does not match this payment");
        if (!Set.of("SUCCESSFUL", "PARTIALLY_REFUNDED").contains(String.valueOf(t.get("status"))))
            throw ApiException.bad("Only successful payments can be disputed");
        if (disputes.existsByTransactionRefAndStatusNotIn(txRef, CLOSED)) throw ApiException.conflict("This payment already has an open dispute");
        Dispute d = new Dispute();
        d.setDisputeRef("DSP-" + Refs.code(8));
        d.setMerchantId((String) t.get("merchantId"));
        d.setBusinessName((String) t.get("businessName"));
        d.setTransactionRef(txRef);
        long amount = Maps.lng(b, "amount", 0);
        long txAmount = ((Number) t.get("amount")).longValue();
        d.setAmount(amount <= 0 || amount > txAmount ? txAmount : amount);
        d.setCategory(Optional.ofNullable(Maps.str(b, "category")).orElse("NOT_RECEIVED").toUpperCase());
        d.setRaisedBy(byCustomer ? "CUSTOMER" : "QUICKPAY");
        d.setCustomerEmail((String) t.get("customerEmail"));
        d.setReason(Maps.req(b, "reason"));
        d.setStatus("AWAITING_MERCHANT");
        d.setRespondBy(Instant.now().plusSeconds(3 * 86400));
        d.setCreatedAt(Instant.now());
        disputes.save(d);
        notify.inApp(d.getMerchantId(), "DISPUTE_OPENED", "New dispute " + d.getDisputeRef(),
                "A customer disputed NGN " + naira(d.getAmount()) + " on " + txRef + ". Respond within 3 days.");
        Map<String, Object> m = client.get("identity", "/internal/merchants/" + d.getMerchantId());
        notify.email(d.getMerchantId(), (String) m.get("email"), "DISPUTE_OPENED", "Action needed: dispute " + d.getDisputeRef(),
                "Reason: " + d.getReason() + ". Upload evidence or accept the claim before " + d.getRespondBy() + ".");
        notify.email(d.getMerchantId(), d.getCustomerEmail(), "DISPUTE_RECEIVED", "We received your dispute " + d.getDisputeRef(),
                "We have asked " + d.getBusinessName() + " to respond. We will email you the outcome.");
        audit.log(d.getMerchantId(), actor, "DISPUTE_OPENED", d.getDisputeRef() + " on " + txRef);
        return view(d, true);
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> respond(Principal p, String merchantId, String ref, Map<String, Object> b) {
        Dispute d = get(ref);
        if (!d.getMerchantId().equals(merchantId)) throw ApiException.notFound("Dispute not found");
        if (CLOSED.contains(d.getStatus())) throw ApiException.bad("This dispute is closed");
        boolean accept = Maps.bool(b, "accept");
        d.setMerchantAccepted(accept);
        d.setMerchantResponse(Maps.str(b, "response"));
        d.setRespondedAt(Instant.now());
        d.setStatus(accept ? "MERCHANT_ACCEPTED" : "UNDER_REVIEW");
        for (Map<String, Object> f : (List<Map<String, Object>>) b.getOrDefault("evidence", List.of())) {
            String data = Maps.req(f, "dataUrl");
            if (data.length() > 3_000_000) throw ApiException.bad("Each file must be under 2 MB");
            Evidence e = new Evidence();
            e.setDisputeRef(ref);
            e.setFileName(Maps.req(f, "fileName"));
            e.setContentType(Maps.str(f, "contentType"));
            e.setDataUrl(data);
            e.setUploadedBy(p.email());
            e.setCreatedAt(Instant.now());
            evidence.save(e);
        }
        if (!accept && (d.getMerchantResponse() == null || d.getMerchantResponse().isBlank()) && evidence.findByDisputeRefOrderByIdAsc(ref).isEmpty())
            throw ApiException.bad("Write a response or upload evidence");
        notify.email(merchantId, adminEmail, "DISPUTE_RESPONSE", "Merchant responded to " + ref,
                d.getBusinessName() + (accept ? " accepted the claim." : " sent evidence for review."));
        audit.log(merchantId, p, accept ? "DISPUTE_ACCEPTED" : "DISPUTE_EVIDENCE_SENT", ref);
        if (accept) return resolve(null, ref, "CUSTOMER", "Merchant accepted the claim");
        return view(d, true);
    }

    @Transactional
    public Map<String, Object> resolve(Principal admin, String ref, String winner, String note) {
        Dispute d = get(ref);
        if (CLOSED.contains(d.getStatus())) throw ApiException.bad("Already resolved");
        boolean customer = "CUSTOMER".equalsIgnoreCase(winner);
        d.setWinner(customer ? "CUSTOMER" : "MERCHANT");
        d.setStatus(customer ? "RESOLVED_CUSTOMER_WON" : "RESOLVED_MERCHANT_WON");
        d.setResolutionNote(note);
        d.setResolvedBy(admin == null ? "merchant" : admin.email());
        d.setResolvedAt(Instant.now());
        if (customer) {
            bus.publish(Topics.DISPUTE, "DISPUTE_CUSTOMER_WON", Map.of("reference", d.getTransactionRef(), "amount", d.getAmount(),
                    "disputeRef", d.getDisputeRef(), "merchantId", d.getMerchantId()));
        }
        notify.inApp(d.getMerchantId(), "DISPUTE_RESOLVED", "Dispute " + ref + " resolved",
                customer ? "Resolved in the customer's favour. NGN " + naira(d.getAmount()) + " will be refunded from your wallet."
                        : "Resolved in your favour. No money moves.");
        notify.email(d.getMerchantId(), d.getCustomerEmail(), "DISPUTE_OUTCOME", "Outcome of dispute " + ref,
                customer ? "Good news: your refund of NGN " + naira(d.getAmount()) + " is on its way."
                        : "After review, the payment stands. Reason: " + (note == null ? "merchant provided proof" : note));
        audit.log(d.getMerchantId(), admin, "DISPUTE_RESOLVED", ref + " winner " + d.getWinner());
        return view(d, true);
    }

    public List<Map<String, Object>> list(String merchantId) {
        return (merchantId == null ? disputes.findAllByOrderByIdDesc() : disputes.findByMerchantIdOrderByIdDesc(merchantId))
                .stream().map(d -> view(d, false)).toList();
    }

    public Map<String, Object> one(String merchantId, String ref) {
        Dispute d = get(ref);
        if (merchantId != null && !d.getMerchantId().equals(merchantId)) throw ApiException.notFound("Dispute not found");
        return view(d, true);
    }

    Map<String, Object> view(Dispute d, boolean withEvidence) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("disputeRef", d.getDisputeRef());
        v.put("merchantId", d.getMerchantId());
        v.put("businessName", d.getBusinessName());
        v.put("transactionRef", d.getTransactionRef());
        v.put("amount", d.getAmount());
        v.put("category", d.getCategory());
        v.put("raisedBy", d.getRaisedBy());
        v.put("customerEmail", d.getCustomerEmail());
        v.put("reason", d.getReason());
        v.put("status", d.getStatus());
        v.put("merchantResponse", d.getMerchantResponse());
        v.put("merchantAccepted", d.isMerchantAccepted());
        v.put("winner", d.getWinner());
        v.put("resolutionNote", d.getResolutionNote());
        v.put("resolvedBy", d.getResolvedBy());
        v.put("respondBy", d.getRespondBy().toString());
        v.put("createdAt", d.getCreatedAt().toString());
        v.put("resolvedAt", d.getResolvedAt() == null ? null : d.getResolvedAt().toString());
        if (withEvidence) {
            v.put("evidence", evidence.findByDisputeRefOrderByIdAsc(d.getDisputeRef()).stream().map(e -> Map.of(
                    "id", e.getId(), "fileName", e.getFileName(), "contentType", String.valueOf(e.getContentType()),
                    "dataUrl", e.getDataUrl(), "uploadedBy", e.getUploadedBy(), "createdAt", e.getCreatedAt().toString())).toList());
        }
        return v;
    }

    @Transactional
    public Map<String, Object> openTicket(Principal p, String merchantId, Map<String, Object> b) {
        Ticket t = new Ticket();
        t.setTicketRef("TKT-" + Refs.code(6));
        t.setMerchantId(merchantId);
        t.setCreatedBy(p.email());
        t.setCategory(Optional.ofNullable(Maps.str(b, "category")).orElse("GENERAL"));
        t.setSubject(Maps.req(b, "subject"));
        t.setThread(write(List.of(msg(p.email(), "MERCHANT", Maps.req(b, "message")))));
        t.setStatus("OPEN");
        t.setCreatedAt(Instant.now());
        t.setUpdatedAt(Instant.now());
        tickets.save(t);
        notify.email(merchantId, adminEmail, "SUPPORT_TICKET", "New ticket " + t.getTicketRef() + ": " + t.getSubject(), Maps.str(b, "message"));
        audit.log(merchantId, p, "SUPPORT_TICKET_OPENED", t.getTicketRef());
        return ticketView(t);
    }

    @Transactional
    public Map<String, Object> reply(Principal p, String merchantId, String ref, String message, String status) {
        Ticket t = tickets.findByTicketRef(ref).orElseThrow(() -> ApiException.notFound("Ticket not found"));
        if (merchantId != null && !t.getMerchantId().equals(merchantId)) throw ApiException.notFound("Ticket not found");
        List<Map<String, Object>> th = new ArrayList<>(read(t.getThread()));
        if (message != null && !message.isBlank()) th.add(msg(p.email(), p.isAdmin() ? "QUICKPAY" : "MERCHANT", message));
        t.setThread(write(th));
        if (status != null) t.setStatus(status);
        else if (p.isAdmin()) t.setStatus("ANSWERED");
        else t.setStatus("OPEN");
        t.setUpdatedAt(Instant.now());
        if (p.isAdmin()) notify.inApp(t.getMerchantId(), "SUPPORT_REPLY", "QuickPay replied to " + ref, message);
        return ticketView(t);
    }

    public List<Map<String, Object>> tickets(String merchantId) {
        return (merchantId == null ? tickets.findAllByOrderByIdDesc() : tickets.findByMerchantIdOrderByIdDesc(merchantId))
                .stream().map(this::ticketView).toList();
    }

    Map<String, Object> ticketView(Ticket t) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("ticketRef", t.getTicketRef());
        v.put("merchantId", t.getMerchantId());
        v.put("createdBy", t.getCreatedBy());
        v.put("category", t.getCategory());
        v.put("subject", t.getSubject());
        v.put("status", t.getStatus());
        v.put("thread", read(t.getThread()));
        v.put("createdAt", t.getCreatedAt().toString());
        v.put("updatedAt", t.getUpdatedAt().toString());
        return v;
    }

    private Map<String, Object> msg(String by, String side, String text) {
        return Map.of("by", by, "side", side, "message", text, "at", Instant.now().toString());
    }

    private List<Map<String, Object>> read(String s) {
        try {
            return mapper.readValue(s, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    private String write(List<Map<String, Object>> l) {
        try {
            return mapper.writeValueAsString(l);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String naira(long k) {
        return String.format("%,.2f", k / 100.0);
    }
}
