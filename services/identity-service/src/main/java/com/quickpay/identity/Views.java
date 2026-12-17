package com.quickpay.identity;

import com.quickpay.identity.domain.*;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class Views {
    private Views() {
    }

    static String s(Object o) {
        return o == null ? null : o.toString();
    }

    static Map<String, Object> merchant(Merchant m) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("merchantId", m.getMerchantId());
        v.put("businessName", m.getBusinessName());
        v.put("businessType", m.getBusinessType());
        v.put("industry", m.getIndustry());
        v.put("email", m.getEmail());
        v.put("phone", m.getPhone());
        v.put("ownerName", m.getOwnerName());
        v.put("status", m.getStatus());
        v.put("kycStatus", m.getKycStatus());
        v.put("kycNote", m.getKycNote());
        v.put("rcNumber", m.getRcNumber());
        v.put("tin", m.getTin());
        v.put("address", m.getAddress());
        v.put("website", m.getWebsite());
        v.put("directorName", m.getDirectorName());
        v.put("directorBvn", m.getDirectorBvnLast4() == null ? null : "*******" + m.getDirectorBvnLast4());
        v.put("bvnVerified", m.isBvnVerified());
        v.put("directorNin", m.getDirectorNinLast4() == null ? null : "*******" + m.getDirectorNinLast4());
        v.put("cacDocumentName", m.getCacDocumentName());
        v.put("proofOfAddressName", m.getProofOfAddressName());
        v.put("kycSubmittedAt", s(m.getKycSubmittedAt()));
        v.put("kycReviewedAt", s(m.getKycReviewedAt()));
        v.put("referralCode", m.getReferralCode());
        v.put("referredBy", m.getReferredBy());
        v.put("liveEnabled", m.isLiveEnabled());
        v.put("callbackUrl", m.getCallbackUrl());
        v.put("webhookUrl", m.getWebhookUrl());
        v.put("ipAllowlist", ips(m.getIpAllowlist()));
        v.put("paymentChannels", channels(m.getPaymentChannels()));
        v.put("createdAt", s(m.getCreatedAt()));
        return v;
    }

    static List<String> channels(String c) {
        if (c == null || c.isBlank()) return List.of("CARD", "TRANSFER", "USSD", "WALLET");
        return Arrays.stream(c.split(",")).map(String::trim).filter(x -> !x.isEmpty()).toList();
    }

    static List<Map<String, Object>> ips(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        return Arrays.stream(raw.split(";")).filter(x -> !x.isBlank()).map(x -> {
            String[] p = x.split("\\|", 2);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("ip", p[0]);
            m.put("label", p.length > 1 ? p[1] : "");
            return m;
        }).toList();
    }

    static Map<String, Object> account(SettlementAccount a) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("id", a.getId());
        v.put("bankCode", a.getBankCode());
        v.put("bankName", a.getBankName());
        v.put("accountNumber", a.getAccountNumber());
        v.put("accountName", a.getAccountName());
        v.put("primary", a.isPrimaryAccount());
        v.put("instant", a.isInstant());
        v.put("settlementSpeed", a.isInstant() ? "INSTANT" : "T+1");
        return v;
    }

    static Map<String, Object> customer(Customer c) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("id", c.getId());
        v.put("customerId", c.getCustomerId());
        v.put("merchantId", c.getMerchantId());
        v.put("firstName", c.getFirstName());
        v.put("lastName", c.getLastName());
        v.put("name", ((c.getFirstName() == null ? "" : c.getFirstName()) + " " + (c.getLastName() == null ? "" : c.getLastName())).trim());
        v.put("email", c.getEmail());
        v.put("phone", c.getPhone());
        v.put("blacklisted", c.isBlacklisted());
        v.put("createdAt", s(c.getCreatedAt()));
        return v;
    }

    static Map<String, Object> plan(Plan p) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("id", p.getId());
        v.put("planId", p.getPlanId());
        v.put("name", p.getName());
        v.put("description", p.getDescription());
        v.put("amount", p.getAmount());
        v.put("interval", p.getBillingInterval());
        v.put("totalCharges", p.getTotalCharges());
        v.put("status", p.getStatus());
        v.put("createdAt", s(p.getCreatedAt()));
        return v;
    }

    static Map<String, Object> link(PaymentLink l, String checkoutBase) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("id", l.getId());
        v.put("code", l.getCode());
        v.put("merchantId", l.getMerchantId());
        v.put("name", l.getName());
        v.put("description", l.getDescription());
        v.put("type", l.getLinkType());
        v.put("amount", l.getAmount());
        v.put("planId", l.getPlanId());
        v.put("mode", l.getMode());
        v.put("status", l.getStatus());
        v.put("expiresAt", s(l.getExpiresAt()));
        v.put("maxPayments", l.getMaxPayments());
        v.put("paymentsCount", l.getPaymentsCount());
        v.put("totalCollected", l.getTotalCollected());
        v.put("redirectUrl", l.getRedirectUrl());
        v.put("channels", channels(l.getChannels()));
        v.put("url", checkoutBase + "/pay/" + l.getCode());
        v.put("createdAt", s(l.getCreatedAt()));
        return v;
    }

    static Map<String, Object> subscription(Subscription s) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("id", s.getId());
        v.put("subscriptionId", s.getSubscriptionId());
        v.put("merchantId", s.getMerchantId());
        v.put("customerId", s.getCustomerId());
        v.put("customerEmail", s.getCustomerEmail());
        v.put("customerName", s.getCustomerName());
        v.put("planId", s.getPlanId());
        v.put("planName", s.getPlanName());
        v.put("cardToken", s.getCardToken());
        v.put("cardLast4", s.getCardLast4());
        v.put("amount", s.getAmount());
        v.put("interval", s.getBillingInterval());
        v.put("totalCharges", s.getTotalCharges());
        v.put("chargesDone", s.getChargesDone());
        v.put("status", s.getStatus());
        v.put("mode", s.getMode());
        v.put("nextChargeAt", s(s.getNextChargeAt()));
        v.put("lastChargedAt", s(s.getLastChargedAt()));
        v.put("createdAt", s(s.getCreatedAt()));
        return v;
    }
}
