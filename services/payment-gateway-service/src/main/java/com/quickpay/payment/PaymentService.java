package com.quickpay.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quickpay.common.*;
import com.quickpay.common.events.EventBus;
import com.quickpay.common.events.Topics;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class PaymentService {
    static final String DECLINED_CARD = "4000000000000002";
    private static final long MIN_AMOUNT = 10_000;
    private final TxnRepository txns;
    private final ServiceClient client;
    private final EventBus bus;
    private final Notify notify;
    private final Audit audit;
    private final Webhooks webhooks;
    private final String cardOtp;
    private final String checkoutBase;
    private final ObjectMapper mapper = new ObjectMapper();

    public PaymentService(TxnRepository txns, ServiceClient client, EventBus bus, Notify notify, Audit audit, Webhooks webhooks,
                          @Value("${QP_CARD_OTP:123456}") String cardOtp,
                          @Value("${QP_CHECKOUT_URL:http://localhost:5180}") String checkoutBase) {
        this.txns = txns;
        this.client = client;
        this.bus = bus;
        this.notify = notify;
        this.audit = audit;
        this.webhooks = webhooks;
        this.cardOtp = cardOtp;
        this.checkoutBase = checkoutBase.replaceAll("/$", "");
    }

    Txn byRef(String ref) {
        return txns.findByReference(ref).orElseThrow(() -> ApiException.notFound("Transaction not found"));
    }

    /** Checkout page starts a payment from a payment link or an invoice. */
    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> initiate(Map<String, Object> b) {
        String linkCode = Maps.str(b, "linkCode");
        String invoiceRef = Maps.str(b, "invoiceRef");
        String email = Maps.req(b, "email").toLowerCase();
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) throw ApiException.bad("Enter a valid email");
        Txn t = new Txn();
        if (linkCode != null) {
            Map<String, Object> link = client.get("identity", "/internal/links/" + linkCode);
            if (!Boolean.TRUE.equals(link.get("payable"))) throw ApiException.bad(String.valueOf(link.get("problem")));
            Object fixed = link.get("amount");
            long amount = fixed != null ? ((Number) fixed).longValue() : Maps.lng(b, "amount", 0);
            if (amount < MIN_AMOUNT) throw ApiException.bad("Minimum amount is ₦100");
            t.setAmount(amount);
            t.setMerchantId((String) link.get("merchantId"));
            t.setBusinessName((String) link.get("businessName"));
            t.setMode((String) link.get("mode"));
            t.setSource("SUBSCRIPTION".equals(link.get("type")) ? "SUBSCRIPTION_LINK" : "PAYMENT_LINK");
            t.setLinkCode(linkCode);
            t.setPlanId((String) link.get("planId"));
            t.setRedirectUrl((String) link.get("redirectUrl"));
            t.setAllowedChannels(String.join(",", (List<String>) link.get("channels")));
        } else if (invoiceRef != null) {
            Map<String, Object> inv = client.get("invoicing", "/internal/invoices/" + invoiceRef);
            if ("PAID".equals(inv.get("status"))) throw ApiException.bad("This invoice is already paid");
            if ("CANCELLED".equals(inv.get("status"))) throw ApiException.bad("This invoice was cancelled");
            t.setAmount(((Number) inv.get("total")).longValue());
            t.setMerchantId((String) inv.get("merchantId"));
            t.setBusinessName((String) inv.get("businessName"));
            t.setMode((String) inv.get("mode"));
            t.setSource("INVOICE");
            t.setInvoiceRef(invoiceRef);
            Map<String, Object> m = client.get("identity", "/internal/merchants/" + t.getMerchantId());
            t.setAllowedChannels(String.join(",", (List<String>) m.get("paymentChannels")));
        } else {
            throw ApiException.bad("linkCode or invoiceRef is required");
        }
        Map<String, Object> cust = client.post("identity", "/internal/customers/upsert",
                mapOf("merchantId", t.getMerchantId(), "email", email, "name", Maps.str(b, "name"), "phone", Maps.str(b, "phone")));
        t.setCustomerId((String) cust.get("customerId"));
        t.setCustomerEmail(email);
        t.setCustomerName(Maps.str(b, "name"));
        t.setCustomerPhone(Maps.str(b, "phone"));
        return checkoutView(create(t));
    }

    /** Merchant's own server starts a payment through the public API (api-gateway). */
    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> initializeFromApi(Map<String, Object> b) {
        String merchantId = Maps.req(b, "merchantId");
        String merchantRef = Maps.str(b, "reference");
        if (merchantRef != null && txns.findFirstByMerchantIdAndMerchantReference(merchantId, merchantRef).isPresent())
            throw ApiException.conflict("Duplicate reference: " + merchantRef);
        long amount = Maps.lng(b, "amount", 0);
        if (amount < MIN_AMOUNT) throw ApiException.bad("amount is in kobo and must be at least 10000 (₦100)");
        Map<String, Object> m = client.get("identity", "/internal/merchants/" + merchantId);
        String email = Maps.req(b, "email").toLowerCase();
        Map<String, Object> cust = client.post("identity", "/internal/customers/upsert",
                mapOf("merchantId", merchantId, "email", email, "name", Maps.str(b, "name"), "phone", Maps.str(b, "phone")));
        Txn t = new Txn();
        t.setMerchantId(merchantId);
        t.setBusinessName((String) m.get("businessName"));
        t.setMode(Maps.req(b, "mode"));
        t.setSource("API");
        t.setAmount(amount);
        t.setMerchantReference(merchantRef);
        t.setCustomerId((String) cust.get("customerId"));
        t.setCustomerEmail(email);
        t.setCustomerName(Maps.str(b, "name"));
        t.setCallbackUrl(Optional.ofNullable(Maps.str(b, "callbackUrl")).orElse((String) m.get("callbackUrl")));
        t.setAllowedChannels(String.join(",", (List<String>) m.get("paymentChannels")));
        Object meta = b.get("metadata");
        if (meta != null) {
            try {
                t.setMetadata(mapper.writeValueAsString(meta));
            } catch (Exception ignored) {
            }
        }
        create(t);
        return mapOf("reference", t.getReference(), "merchantReference", merchantRef,
                "checkoutUrl", checkoutBase + "/checkout/" + t.getReference(), "amount", amount, "status", t.getStatus());
    }

    private Txn create(Txn t) {
        t.setReference(Refs.ref("QP"));
        t.setCurrency("NGN");
        t.setStatus("PENDING");
        t.setSettlementStatus("NOT_DUE");
        t.setCreatedAt(Instant.now());
        return txns.save(t);
    }

    public Map<String, Object> checkout(String ref) {
        return checkoutView(byRef(ref));
    }

    @Transactional
    public Map<String, Object> payCard(String ref, Map<String, Object> b) {
        Txn t = payable(ref, "CARD");
        String pan = Maps.req(b, "pan").replaceAll("\\s", "");
        if (!pan.matches("\\d{13,19}") || !luhn(pan)) throw ApiException.bad("Card number is not valid");
        String exp = Maps.req(b, "expiry").replaceAll("\\s", "");
        if (!exp.matches("(0[1-9]|1[0-2])/\\d{2}")) throw ApiException.bad("Expiry must be MM/YY");
        YearMonth ym = YearMonth.of(2000 + Integer.parseInt(exp.substring(3)), Integer.parseInt(exp.substring(0, 2)));
        if (ym.isBefore(YearMonth.now())) throw ApiException.bad("This card has expired");
        if (!Maps.req(b, "cvv").matches("\\d{3,4}")) throw ApiException.bad("CVV must be 3 digits");
        t.setChannel("CARD");
        t.setCardLast4(pan.substring(pan.length() - 4));
        t.setCardBrand(pan.startsWith("4") ? "VISA" : pan.startsWith("5") ? "MASTERCARD" : pan.startsWith("506") ? "VERVE" : "CARD");
        if (pan.equals(DECLINED_CARD)) {
            t.setStatus("FAILED");
            t.setFailureReason("Declined by issuer: insufficient funds");
            audit.log(t.getMerchantId(), null, "PAYMENT_FAILED", t.getReference() + " card declined");
            return checkoutView(t);
        }
        t.setCardToken("CTK_" + Refs.hex(12));
        t.setOtpCode(cardOtp);
        t.setStatus("OTP_REQUIRED");
        notify.sms(t.getMerchantId(), Optional.ofNullable(t.getCustomerPhone()).orElse(t.getCustomerEmail()), "CARD_OTP",
                "Your QuickPay card OTP is " + cardOtp + " for NGN " + naira(t.getAmount()) + " to " + t.getBusinessName());
        return checkoutView(t);
    }

    @Transactional
    public Map<String, Object> payWallet(String ref, Map<String, Object> b) {
        Txn t = payable(ref, "WALLET");
        String phone = Maps.req(b, "phone");
        if (!phone.matches("0\\d{10}")) throw ApiException.bad("Enter the 11-digit phone number on your QuickPay wallet");
        t.setChannel("WALLET");
        t.setCustomerPhone(phone);
        t.setOtpCode(cardOtp);
        t.setStatus("OTP_REQUIRED");
        notify.sms(t.getMerchantId(), phone, "WALLET_OTP", "Approve NGN " + naira(t.getAmount()) + " to " + t.getBusinessName() + " with OTP " + cardOtp);
        return checkoutView(t);
    }

    @Transactional
    public Map<String, Object> verifyOtp(String ref, String otp) {
        Txn t = byRef(ref);
        if (!"OTP_REQUIRED".equals(t.getStatus())) throw ApiException.bad("This payment is not waiting for an OTP");
        if (!Objects.equals(t.getOtpCode(), otp)) throw ApiException.bad("Wrong OTP");
        t.setOtpCode(null);
        markPaid(t);
        return checkoutView(t);
    }

    @Transactional
    public Map<String, Object> startTransfer(String ref) {
        Txn t = payable(ref, "TRANSFER");
        t.setChannel("TRANSFER");
        t.setTransferBankName("QuickPay MFB");
        t.setTransferAccountNumber("99" + Refs.digits(8));
        t.setStatus("AWAITING_TRANSFER");
        return checkoutView(t);
    }

    /** Stands in for the bank's inflow notice on the one-time account (WayaBank VA webhook in WayaQuick). */
    @Transactional
    public Map<String, Object> confirmTransfer(String ref) {
        Txn t = byRef(ref);
        if (!"AWAITING_TRANSFER".equals(t.getStatus()) && !"AWAITING_USSD".equals(t.getStatus()))
            throw ApiException.bad("This payment is not waiting for a transfer");
        markPaid(t);
        return checkoutView(t);
    }

    @Transactional
    public Map<String, Object> startUssd(String ref, String bank) {
        Txn t = payable(ref, "USSD");
        t.setChannel("USSD");
        String code = switch (Optional.ofNullable(bank).orElse("GTB")) {
            case "ACCESS" -> "*901*000*";
            case "ZENITH" -> "*966*000*";
            case "UBA" -> "*919*000*";
            default -> "*737*000*";
        };
        t.setUssdCode(code + t.getReference().substring(t.getReference().length() - 6) + "#");
        t.setStatus("AWAITING_USSD");
        return checkoutView(t);
    }

    @Transactional
    public Map<String, Object> cancel(String ref) {
        Txn t = byRef(ref);
        if (Set.of("PENDING", "OTP_REQUIRED", "AWAITING_TRANSFER", "AWAITING_USSD").contains(t.getStatus())) t.setStatus("ABANDONED");
        return checkoutView(t);
    }

    private Txn payable(String ref, String channel) {
        Txn t = byRef(ref);
        if (!Set.of("PENDING", "OTP_REQUIRED", "AWAITING_TRANSFER", "AWAITING_USSD", "FAILED").contains(t.getStatus()))
            throw ApiException.bad("This payment is already " + t.getStatus().toLowerCase());
        if (t.getAllowedChannels() != null && !Arrays.asList(t.getAllowedChannels().split(",")).contains(channel))
            throw ApiException.bad(channel + " is not available for this payment");
        t.setFailureReason(null);
        return t;
    }

    /** Payment succeeded: tell settlement (fee + wallet), invoicing, the customer, the merchant and their webhook. */
    void markPaid(Txn t) {
        t.setStatus("SUCCESSFUL");
        t.setPaidAt(Instant.now());
        t.setSettlementStatus("PENDING");
        txns.save(t);
        Map<String, Object> ev = mapOf("reference", t.getReference(), "merchantId", t.getMerchantId(), "amount", t.getAmount(),
                "channel", t.getChannel(), "mode", t.getMode(), "customerEmail", t.getCustomerEmail(), "paidAt", t.getPaidAt().toString(),
                "businessName", t.getBusinessName());
        bus.publish(Topics.SETTLEMENT, "PAYMENT_SUCCESSFUL", ev);
        if (t.getInvoiceRef() != null) {
            bus.publish(Topics.INVOICE, "INVOICE_PAID", mapOf("invoiceRef", t.getInvoiceRef(), "reference", t.getReference(),
                    "amount", t.getAmount(), "paidAt", t.getPaidAt().toString()));
        }
        notify.email(t.getMerchantId(), t.getCustomerEmail(), "PAYMENT_RECEIPT", "Receipt from " + t.getBusinessName(),
                "You paid NGN " + naira(t.getAmount()) + " to " + t.getBusinessName() + ". Reference " + t.getReference() + ".");
        notify.inApp(t.getMerchantId(), "PAYMENT_RECEIVED", "Payment received",
                "NGN " + naira(t.getAmount()) + " from " + t.getCustomerEmail() + " by " + t.getChannel());
        audit.log(t.getMerchantId(), null, "PAYMENT_SUCCESSFUL", t.getReference() + " NGN " + naira(t.getAmount()) + " via " + t.getChannel());
        webhooks.send(t.getMerchantId(), t.getReference(), "charge.success", publicView(t));
        try {
            if (t.getLinkCode() != null) client.post("identity", "/internal/links/" + t.getLinkCode() + "/paid", Map.of("amount", t.getAmount()));
            if ("SUBSCRIPTION_LINK".equals(t.getSource()) && t.getPlanId() != null && t.getCardToken() != null) {
                Map<String, Object> s = client.post("identity", "/internal/subscriptions", mapOf("planId", t.getPlanId(),
                        "customerId", t.getCustomerId(), "customerEmail", t.getCustomerEmail(), "customerName", t.getCustomerName(),
                        "linkCode", t.getLinkCode(), "cardToken", t.getCardToken(), "cardLast4", t.getCardLast4(), "mode", t.getMode()));
                t.setSubscriptionId((String) s.get("subscriptionId"));
            }
        } catch (Exception e) {
            log.warn("post-payment update failed for {}: {}", t.getReference(), e.getMessage());
        }
    }

    /** Settlement told us what happened to the money. This is the step WayaQuick's "settled status" bug sits on. */
    @Transactional
    public void applySettlement(Map<String, Object> d) {
        Txn t = txns.findByReference(Maps.req(d, "reference")).orElse(null);
        if (t == null) {
            log.warn("[SETTLEMENT-CALLBACK] unknown reference {}", d.get("reference"));
            return;
        }
        String status = Maps.req(d, "settlementStatus");
        if ("SETTLED".equals(t.getSettlementStatus()) && !"SETTLED".equals(status)) return;
        t.setSettlementStatus(status);
        if (d.get("fee") != null) t.setFee(Maps.lng(d, "fee", 0));
        if (d.get("netAmount") != null) t.setNetAmount(Maps.lng(d, "netAmount", 0));
        if (d.get("settlementReferenceId") != null) t.setSettlementReferenceId(Maps.str(d, "settlementReferenceId"));
        if ("SETTLED".equals(status)) {
            String at = Maps.str(d, "settledAt");
            t.setSettlementDate(at == null ? Instant.now() : Instant.parse(at));
        }
    }

    @Transactional
    public Map<String, Object> refund(Principal p, String merchantId, String ref, long amount, String reason) {
        Txn t = byRef(ref);
        if (merchantId != null && !t.getMerchantId().equals(merchantId)) throw ApiException.notFound("Transaction not found");
        return doRefund(p, t, amount, reason);
    }

    Map<String, Object> doRefund(Principal p, Txn t, long amount, String reason) {
        if (!Set.of("SUCCESSFUL", "PARTIALLY_REFUNDED").contains(t.getStatus())) throw ApiException.bad("Only successful payments can be refunded");
        long left = t.getAmount() - t.getRefundedAmount();
        long amt = amount <= 0 ? left : amount;
        if (amt > left) throw ApiException.bad("You can refund at most NGN " + naira(left));
        client.post("va", "/internal/wallets/refund", mapOf("merchantId", t.getMerchantId(), "amount", amt, "reference", t.getReference(),
                "reason", reason));
        t.setRefundedAmount(t.getRefundedAmount() + amt);
        t.setStatus(t.getRefundedAmount() >= t.getAmount() ? "REFUNDED" : "PARTIALLY_REFUNDED");
        notify.email(t.getMerchantId(), t.getCustomerEmail(), "REFUND", "Refund from " + t.getBusinessName(),
                "NGN " + naira(amt) + " is on its way back to you. Reference " + t.getReference() + ".");
        audit.log(t.getMerchantId(), p, "REFUND", t.getReference() + " NGN " + naira(amt) + (reason == null ? "" : " - " + reason));
        webhooks.send(t.getMerchantId(), t.getReference(), "refund.processed", publicView(t));
        return merchantView(t);
    }

    /** Recurring charges for subscriptions (runs every minute, like the recurrent-charge job in WayaQuick). */
    @Scheduled(fixedDelay = 60000, initialDelay = 45000)
    public void chargeDueSubscriptions() {
        try {
            for (Map<String, Object> s : client.getList("identity", "/internal/subscriptions/due")) chargeSubscription(s);
        } catch (Exception e) {
            log.debug("subscription job skipped: {}", e.getMessage());
        }
    }

    @Transactional
    public Map<String, Object> chargeSubscription(Map<String, Object> s) {
        Map<String, Object> m = client.get("identity", "/internal/merchants/" + Maps.str(s, "merchantId"));
        Txn t = new Txn();
        t.setMerchantId(Maps.str(s, "merchantId"));
        t.setBusinessName((String) m.get("businessName"));
        t.setMode(Maps.str(s, "mode"));
        t.setSource("SUBSCRIPTION");
        t.setSubscriptionId(Maps.str(s, "subscriptionId"));
        t.setPlanId(Maps.str(s, "planId"));
        t.setAmount(Maps.lng(s, "amount", 0));
        t.setCustomerId(Maps.str(s, "customerId"));
        t.setCustomerEmail(Maps.str(s, "customerEmail"));
        t.setCustomerName(Maps.str(s, "customerName"));
        t.setChannel("CARD");
        t.setCardToken(Maps.str(s, "cardToken"));
        t.setCardLast4(Maps.str(s, "cardLast4"));
        create(t);
        markPaid(t);
        client.post("identity", "/internal/subscriptions/" + t.getSubscriptionId() + "/charged", Map.of("success", true));
        return merchantView(t);
    }

    public Map<String, Object> chargeNow(String merchantId, String subscriptionId) {
        client.post("identity", "/internal/subscriptions/" + subscriptionId + "/make-due", Map.of("merchantId", merchantId));
        return chargeSubscription(client.get("identity", "/internal/subscriptions/" + subscriptionId));
    }

    @Scheduled(fixedDelay = 300000, initialDelay = 60000)
    @Transactional
    public void abandonStale() {
        txns.findByStatusInAndCreatedAtBefore(List.of("PENDING", "OTP_REQUIRED", "AWAITING_TRANSFER", "AWAITING_USSD"),
                Instant.now().minus(Duration.ofMinutes(30))).forEach(t -> t.setStatus("ABANDONED"));
    }

    public List<Map<String, Object>> list(String merchantId, String mode, String status, String q) {
        List<Txn> all = merchantId == null ? txns.findAllByOrderByIdDesc() : txns.findByMerchantIdOrderByIdDesc(merchantId);
        return all.stream()
                .filter(t -> mode == null || mode.isBlank() || mode.equalsIgnoreCase(t.getMode()))
                .filter(t -> status == null || status.isBlank() || status.equalsIgnoreCase(t.getStatus()))
                .filter(t -> q == null || q.isBlank() || (t.getReference() + " " + t.getCustomerEmail() + " " + t.getCustomerName())
                        .toLowerCase().contains(q.toLowerCase()))
                .limit(500).map(this::merchantView).toList();
    }

    public Map<String, Object> stats(String merchantId, String mode) {
        List<Txn> all = (merchantId == null ? txns.findAllByOrderByIdDesc() : txns.findByMerchantIdOrderByIdDesc(merchantId)).stream()
                .filter(t -> mode == null || mode.isBlank() || mode.equalsIgnoreCase(t.getMode())).toList();
        List<Txn> ok = all.stream().filter(t -> Set.of("SUCCESSFUL", "REFUNDED", "PARTIALLY_REFUNDED").contains(t.getStatus())).toList();
        long attempted = all.stream().filter(t -> !"PENDING".equals(t.getStatus())).count();
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("totalVolume", ok.stream().mapToLong(Txn::getAmount).sum());
        s.put("successfulCount", ok.size());
        s.put("totalCount", all.size());
        s.put("failedCount", all.stream().filter(t -> "FAILED".equals(t.getStatus())).count());
        s.put("abandonedCount", all.stream().filter(t -> "ABANDONED".equals(t.getStatus())).count());
        s.put("successRate", attempted == 0 ? 0 : Math.round(ok.size() * 1000.0 / attempted) / 10.0);
        s.put("totalFees", ok.stream().mapToLong(Txn::getFee).sum());
        s.put("refunded", all.stream().mapToLong(Txn::getRefundedAmount).sum());
        s.put("pendingSettlement", ok.stream().filter(t -> !"SETTLED".equals(t.getSettlementStatus())).mapToLong(Txn::getAmount).sum());
        s.put("settledVolume", ok.stream().filter(t -> "SETTLED".equals(t.getSettlementStatus())).mapToLong(Txn::getAmount).sum());
        s.put("byChannel", ok.stream().collect(Collectors.groupingBy(t -> Optional.ofNullable(t.getChannel()).orElse("OTHER"),
                TreeMap::new, Collectors.summingLong(Txn::getAmount))));
        ZoneId lagos = ZoneId.of("Africa/Lagos");
        LocalDate today = LocalDate.now(lagos);
        List<Map<String, Object>> daily = new ArrayList<>();
        for (int i = 13; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            List<Txn> day = ok.stream().filter(t -> t.getPaidAt() != null && t.getPaidAt().atZone(lagos).toLocalDate().equals(d)).toList();
            daily.add(mapOf("date", d.format(DateTimeFormatter.ISO_DATE), "volume", day.stream().mapToLong(Txn::getAmount).sum(), "count", day.size()));
        }
        s.put("daily", daily);
        if (merchantId == null) {
            s.put("byMerchant", ok.stream().collect(Collectors.groupingBy(t -> t.getBusinessName() + " (" + t.getMerchantId() + ")",
                    TreeMap::new, Collectors.summingLong(Txn::getAmount))));
        }
        return s;
    }

    Map<String, Object> merchantView(Txn t) {
        Map<String, Object> v = publicView(t);
        v.put("id", t.getId());
        v.put("merchantId", t.getMerchantId());
        v.put("businessName", t.getBusinessName());
        v.put("source", t.getSource());
        v.put("linkCode", t.getLinkCode());
        v.put("invoiceRef", t.getInvoiceRef());
        v.put("subscriptionId", t.getSubscriptionId());
        v.put("fee", t.getFee());
        v.put("netAmount", t.getNetAmount());
        v.put("refundedAmount", t.getRefundedAmount());
        v.put("settlementStatus", t.getSettlementStatus());
        v.put("settlementReferenceId", t.getSettlementReferenceId());
        v.put("settlementDate", t.getSettlementDate() == null ? null : t.getSettlementDate().toString());
        v.put("failureReason", t.getFailureReason());
        v.put("customerId", t.getCustomerId());
        v.put("customerPhone", t.getCustomerPhone());
        return v;
    }

    Map<String, Object> publicView(Txn t) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("reference", t.getReference());
        v.put("merchantReference", t.getMerchantReference());
        v.put("amount", t.getAmount());
        v.put("currency", t.getCurrency());
        v.put("status", t.getStatus());
        v.put("mode", t.getMode());
        v.put("channel", t.getChannel());
        v.put("customerEmail", t.getCustomerEmail());
        v.put("customerName", t.getCustomerName());
        v.put("cardBrand", t.getCardBrand());
        v.put("cardLast4", t.getCardLast4());
        v.put("createdAt", t.getCreatedAt().toString());
        v.put("paidAt", t.getPaidAt() == null ? null : t.getPaidAt().toString());
        return v;
    }

    Map<String, Object> checkoutView(Txn t) {
        Map<String, Object> v = publicView(t);
        v.put("businessName", t.getBusinessName());
        v.put("channels", t.getAllowedChannels() == null ? List.of() : Arrays.asList(t.getAllowedChannels().split(",")));
        v.put("transferAccountNumber", t.getTransferAccountNumber());
        v.put("transferBankName", t.getTransferBankName());
        v.put("ussdCode", t.getUssdCode());
        v.put("failureReason", t.getFailureReason());
        v.put("redirectUrl", t.getRedirectUrl() != null ? t.getRedirectUrl() : t.getCallbackUrl());
        v.put("source", t.getSource());
        v.put("subscriptionId", t.getSubscriptionId());
        return v;
    }

    static boolean luhn(String pan) {
        int sum = 0;
        boolean dbl = false;
        for (int i = pan.length() - 1; i >= 0; i--) {
            int d = pan.charAt(i) - '0';
            if (dbl) {
                d *= 2;
                if (d > 9) d -= 9;
            }
            sum += d;
            dbl = !dbl;
        }
        return sum % 10 == 0;
    }

    static String naira(long kobo) {
        return String.format("%,.2f", kobo / 100.0);
    }

    static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }
}
