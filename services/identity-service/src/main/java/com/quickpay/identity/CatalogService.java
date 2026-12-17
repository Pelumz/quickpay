package com.quickpay.identity;

import com.quickpay.common.*;
import com.quickpay.identity.domain.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.*;

/** Customers, plans, payment links and subscriptions (all kept in identity-manager in WayaQuick). */
@Service
public class CatalogService {
    private static final Set<String> INTERVALS = Set.of("DAILY", "WEEKLY", "MONTHLY", "QUARTERLY", "YEARLY");
    private final CustomerRepository customers;
    private final PlanRepository plans;
    private final PaymentLinkRepository links;
    private final SubscriptionRepository subs;
    private final MerchantService merchants;
    private final Audit audit;
    private final Notify notify;
    private final String checkoutBase;

    public CatalogService(CustomerRepository customers, PlanRepository plans, PaymentLinkRepository links,
                          SubscriptionRepository subs, MerchantService merchants, Audit audit, Notify notify,
                          @Value("${QP_CHECKOUT_URL:http://localhost:5180}") String checkoutBase) {
        this.customers = customers;
        this.plans = plans;
        this.links = links;
        this.subs = subs;
        this.merchants = merchants;
        this.audit = audit;
        this.notify = notify;
        this.checkoutBase = checkoutBase.replaceAll("/$", "");
    }

    public List<Map<String, Object>> listCustomers(String merchantId) {
        return customers.findByMerchantIdOrderByIdDesc(merchantId).stream().map(Views::customer).toList();
    }

    public Map<String, Object> customer(String merchantId, String customerId) {
        return Views.customer(ownCustomer(merchantId, customerId));
    }

    private Customer ownCustomer(String merchantId, String customerId) {
        return customers.findByCustomerId(customerId).filter(c -> c.getMerchantId().equals(merchantId))
                .orElseThrow(() -> ApiException.notFound("Customer not found"));
    }

    @Transactional
    public Map<String, Object> createCustomer(Principal p, String merchantId, Map<String, Object> b) {
        String email = Maps.req(b, "email").toLowerCase();
        if (customers.findFirstByMerchantIdAndEmailIgnoreCase(merchantId, email).isPresent())
            throw ApiException.conflict("A customer with this email already exists");
        Customer c = newCustomer(merchantId, Maps.req(b, "firstName"), Maps.str(b, "lastName"), email, Maps.str(b, "phone"));
        audit.log(merchantId, p, "CUSTOMER_CREATED", c.getCustomerId() + " " + email);
        return Views.customer(c);
    }

    private Customer newCustomer(String merchantId, String first, String last, String email, String phone) {
        Customer c = new Customer();
        c.setCustomerId("CUS-" + Refs.code(8));
        c.setMerchantId(merchantId);
        c.setFirstName(first);
        c.setLastName(last);
        c.setEmail(email);
        c.setPhone(phone);
        c.setCreatedAt(Instant.now());
        return customers.save(c);
    }

    @Transactional
    public Map<String, Object> updateCustomer(Principal p, String merchantId, String customerId, Map<String, Object> b) {
        Customer c = ownCustomer(merchantId, customerId);
        if (b.containsKey("firstName")) c.setFirstName(Maps.req(b, "firstName"));
        if (b.containsKey("lastName")) c.setLastName(Maps.str(b, "lastName"));
        if (b.containsKey("phone")) c.setPhone(Maps.str(b, "phone"));
        if (b.containsKey("blacklisted")) c.setBlacklisted(Maps.bool(b, "blacklisted"));
        audit.log(merchantId, p, "CUSTOMER_UPDATED", customerId);
        return Views.customer(c);
    }

    @Transactional
    public Map<String, Object> upsertCustomer(Map<String, Object> b) {
        String merchantId = Maps.req(b, "merchantId");
        String email = Maps.req(b, "email").toLowerCase();
        Customer c = customers.findFirstByMerchantIdAndEmailIgnoreCase(merchantId, email).orElse(null);
        if (c == null) {
            String name = Optional.ofNullable(Maps.str(b, "name")).orElse("");
            String[] parts = name.trim().split("\\s+", 2);
            c = newCustomer(merchantId, parts[0].isEmpty() ? email : parts[0], parts.length > 1 ? parts[1] : null, email, Maps.str(b, "phone"));
        }
        if (c.isBlacklisted()) throw ApiException.forbidden("This customer cannot pay this merchant");
        return Views.customer(c);
    }

    public List<Map<String, Object>> listPlans(String merchantId) {
        return plans.findByMerchantIdOrderByIdDesc(merchantId).stream().map(Views::plan).toList();
    }

    @Transactional
    public Map<String, Object> createPlan(Principal p, String merchantId, Map<String, Object> b) {
        Plan pl = new Plan();
        pl.setPlanId("PLN-" + Refs.code(8));
        pl.setMerchantId(merchantId);
        pl.setName(Maps.req(b, "name"));
        pl.setDescription(Maps.str(b, "description"));
        pl.setAmount(positive(Maps.lng(b, "amount", 0)));
        String interval = Maps.req(b, "interval").toUpperCase();
        if (!INTERVALS.contains(interval)) throw ApiException.bad("Interval must be one of " + INTERVALS);
        pl.setBillingInterval(interval);
        long total = Maps.lng(b, "totalCharges", 0);
        pl.setTotalCharges(total <= 0 ? null : (int) total);
        pl.setStatus("ACTIVE");
        pl.setCreatedAt(Instant.now());
        plans.save(pl);
        audit.log(merchantId, p, "PLAN_CREATED", pl.getName());
        return Views.plan(pl);
    }

    @Transactional
    public Map<String, Object> setPlanStatus(Principal p, String merchantId, String planId, String status) {
        Plan pl = plans.findByPlanId(planId).filter(x -> x.getMerchantId().equals(merchantId))
                .orElseThrow(() -> ApiException.notFound("Plan not found"));
        pl.setStatus(status);
        audit.log(merchantId, p, "PLAN_" + status, pl.getName());
        return Views.plan(pl);
    }

    public List<Map<String, Object>> listLinks(String merchantId) {
        return links.findByMerchantIdOrderByIdDesc(merchantId).stream().map(l -> Views.link(l, checkoutBase)).toList();
    }

    @Transactional
    public Map<String, Object> createLink(Principal p, String merchantId, Map<String, Object> b) {
        Merchant m = merchants.get(merchantId);
        PaymentLink l = new PaymentLink();
        String type = Optional.ofNullable(Maps.str(b, "type")).orElse("REUSABLE").toUpperCase();
        if (!Set.of("ONE_TIME", "REUSABLE", "SUBSCRIPTION").contains(type)) throw ApiException.bad("Unknown link type");
        l.setLinkType(type);
        l.setCode(slug(Optional.ofNullable(Maps.str(b, "slug")).orElse(Maps.req(b, "name"))));
        l.setMerchantId(merchantId);
        l.setName(Maps.req(b, "name"));
        l.setDescription(Maps.str(b, "description"));
        String mode = Optional.ofNullable(Maps.str(b, "mode")).orElse(m.isLiveEnabled() ? "LIVE" : "TEST").toUpperCase();
        if ("LIVE".equals(mode) && !m.isLiveEnabled()) throw ApiException.forbidden("Complete KYC before creating live links");
        l.setMode(mode);
        if ("SUBSCRIPTION".equals(type)) {
            Plan pl = plans.findByPlanId(Maps.req(b, "planId")).filter(x -> x.getMerchantId().equals(merchantId))
                    .orElseThrow(() -> ApiException.notFound("Plan not found"));
            l.setPlanId(pl.getPlanId());
            l.setAmount(pl.getAmount());
            l.setChannels("CARD");
        } else {
            long amount = Maps.lng(b, "amount", 0);
            l.setAmount(amount > 0 ? amount : null);
            List<String> ch = Views.channels(m.getPaymentChannels());
            l.setChannels(String.join(",", ch));
        }
        String exp = Maps.str(b, "expiresAt");
        if (exp != null && !exp.isBlank()) l.setExpiresAt(Instant.parse(exp.length() == 10 ? exp + "T23:59:59Z" : exp));
        long max = Maps.lng(b, "maxPayments", 0);
        l.setMaxPayments("ONE_TIME".equals(type) ? Integer.valueOf(1) : (max > 0 ? (int) max : null));
        l.setRedirectUrl(Maps.str(b, "redirectUrl"));
        l.setStatus("ACTIVE");
        l.setCreatedAt(Instant.now());
        links.save(l);
        audit.log(merchantId, p, "PAYMENT_LINK_CREATED", l.getName() + " (" + type + ")");
        return Views.link(l, checkoutBase);
    }

    private String slug(String s) {
        String base = s.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        if (base.length() > 30) base = base.substring(0, 30);
        if (base.isEmpty()) base = "pay";
        String code = base;
        while (links.findByCode(code).isPresent()) code = base + "-" + Refs.code(4).toLowerCase();
        return code;
    }

    @Transactional
    public Map<String, Object> setLinkStatus(Principal p, String merchantId, String code, String status) {
        PaymentLink l = links.findByCode(code).filter(x -> x.getMerchantId().equals(merchantId))
                .orElseThrow(() -> ApiException.notFound("Link not found"));
        l.setStatus(status);
        audit.log(merchantId, p, "PAYMENT_LINK_" + status, l.getName());
        return Views.link(l, checkoutBase);
    }

    /** What the checkout page needs to show a link. */
    public Map<String, Object> publicLink(String code) {
        PaymentLink l = links.findByCode(code).orElseThrow(() -> ApiException.notFound("This payment link does not exist"));
        Merchant m = merchants.get(l.getMerchantId());
        Map<String, Object> v = Views.link(l, checkoutBase);
        v.put("businessName", m.getBusinessName());
        v.put("merchantStatus", m.getStatus());
        String problem = null;
        if (!"ACTIVE".equals(l.getStatus())) problem = "This payment link is no longer active";
        else if (l.getExpiresAt() != null && l.getExpiresAt().isBefore(Instant.now())) problem = "This payment link has expired";
        else if (l.getMaxPayments() != null && l.getPaymentsCount() >= l.getMaxPayments()) problem = "This payment link has been used";
        else if (!"ACTIVE".equals(m.getStatus())) problem = "This business is not accepting payments";
        v.put("payable", problem == null);
        v.put("problem", problem);
        if (l.getPlanId() != null) plans.findByPlanId(l.getPlanId()).ifPresent(pl -> v.put("plan", Views.plan(pl)));
        return v;
    }

    @Transactional
    public Map<String, Object> linkPaid(String code, long amount) {
        PaymentLink l = links.findByCode(code).orElseThrow(() -> ApiException.notFound("Link not found"));
        l.setPaymentsCount(l.getPaymentsCount() + 1);
        l.setTotalCollected(l.getTotalCollected() + amount);
        if (l.getMaxPayments() != null && l.getPaymentsCount() >= l.getMaxPayments()) l.setStatus("COMPLETED");
        return Views.link(l, checkoutBase);
    }

    public List<Map<String, Object>> listSubscriptions(String merchantId) {
        return subs.findByMerchantIdOrderByIdDesc(merchantId).stream().map(Views::subscription).toList();
    }

    @Transactional
    public Map<String, Object> createSubscription(Map<String, Object> b) {
        Plan pl = plans.findByPlanId(Maps.req(b, "planId")).orElseThrow(() -> ApiException.notFound("Plan not found"));
        Subscription s = new Subscription();
        s.setSubscriptionId("SUB-" + Refs.code(8));
        s.setMerchantId(pl.getMerchantId());
        s.setCustomerId(Maps.str(b, "customerId"));
        s.setCustomerEmail(Maps.str(b, "customerEmail"));
        s.setCustomerName(Maps.str(b, "customerName"));
        s.setPlanId(pl.getPlanId());
        s.setPlanName(pl.getName());
        s.setLinkCode(Maps.str(b, "linkCode"));
        s.setCardToken(Maps.req(b, "cardToken"));
        s.setCardLast4(Maps.str(b, "cardLast4"));
        s.setAmount(pl.getAmount());
        s.setBillingInterval(pl.getBillingInterval());
        s.setTotalCharges(pl.getTotalCharges());
        s.setChargesDone(1);
        s.setMode(Optional.ofNullable(Maps.str(b, "mode")).orElse("TEST"));
        s.setLastChargedAt(Instant.now());
        s.setNextChargeAt(next(Instant.now(), pl.getBillingInterval()));
        s.setStatus(pl.getTotalCharges() != null && pl.getTotalCharges() <= 1 ? "COMPLETED" : "ACTIVE");
        s.setCreatedAt(Instant.now());
        subs.save(s);
        audit.log(s.getMerchantId(), null, "SUBSCRIPTION_STARTED", s.getCustomerEmail() + " on " + pl.getName());
        notify.email(s.getMerchantId(), s.getCustomerEmail(), "SUBSCRIPTION_STARTED", "Your subscription to " + pl.getName() + " is active",
                "You will be charged every " + pl.getBillingInterval().toLowerCase() + ". Next charge: " + s.getNextChargeAt());
        return Views.subscription(s);
    }

    public List<Map<String, Object>> dueSubscriptions() {
        return subs.findByStatusAndNextChargeAtBefore("ACTIVE", Instant.now()).stream().map(Views::subscription).toList();
    }

    public Map<String, Object> subscription(String id) {
        return Views.subscription(subs.findBySubscriptionId(id).orElseThrow(() -> ApiException.notFound("Subscription not found")));
    }

    @Transactional
    public Map<String, Object> charged(String id, boolean success) {
        Subscription s = subs.findBySubscriptionId(id).orElseThrow(() -> ApiException.notFound("Subscription not found"));
        if (success) {
            s.setChargesDone(s.getChargesDone() + 1);
            s.setFailedAttempts(0);
            s.setLastChargedAt(Instant.now());
            s.setNextChargeAt(next(Instant.now(), s.getBillingInterval()));
            if (s.getTotalCharges() != null && s.getChargesDone() >= s.getTotalCharges()) s.setStatus("COMPLETED");
        } else {
            s.setFailedAttempts(s.getFailedAttempts() + 1);
            s.setNextChargeAt(Instant.now().plusSeconds(6 * 3600));
            if (s.getFailedAttempts() >= 3) s.setStatus("PAST_DUE");
        }
        return Views.subscription(s);
    }

    @Transactional
    public Map<String, Object> cancelSubscription(Principal p, String merchantId, String id) {
        Subscription s = subs.findBySubscriptionId(id).filter(x -> x.getMerchantId().equals(merchantId))
                .orElseThrow(() -> ApiException.notFound("Subscription not found"));
        s.setStatus("CANCELLED");
        audit.log(merchantId, p, "SUBSCRIPTION_CANCELLED", s.getSubscriptionId());
        notify.email(merchantId, s.getCustomerEmail(), "SUBSCRIPTION_CANCELLED", "Your subscription was cancelled",
                "Your " + s.getPlanName() + " subscription will not be charged again.");
        return Views.subscription(s);
    }

    @Transactional
    public Map<String, Object> makeDue(String merchantId, String id) {
        Subscription s = subs.findBySubscriptionId(id).filter(x -> merchantId == null || x.getMerchantId().equals(merchantId))
                .orElseThrow(() -> ApiException.notFound("Subscription not found"));
        if (!"ACTIVE".equals(s.getStatus())) throw ApiException.bad("Only active subscriptions can be charged");
        s.setNextChargeAt(Instant.now().minusSeconds(1));
        return Views.subscription(s);
    }

    static Instant next(Instant from, String interval) {
        ZonedDateTime z = from.atZone(ZoneOffset.UTC);
        return switch (interval) {
            case "DAILY" -> z.plusDays(1).toInstant();
            case "WEEKLY" -> z.plusWeeks(1).toInstant();
            case "QUARTERLY" -> z.plusMonths(3).toInstant();
            case "YEARLY" -> z.plusYears(1).toInstant();
            default -> z.plusMonths(1).toInstant();
        };
    }

    private static long positive(long v) {
        if (v <= 0) throw ApiException.bad("Amount must be more than zero");
        return v;
    }
}
