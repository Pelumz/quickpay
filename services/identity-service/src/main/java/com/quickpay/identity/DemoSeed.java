package com.quickpay.identity;

import com.quickpay.common.Refs;
import com.quickpay.identity.domain.*;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
public class DemoSeed implements ApplicationRunner {
    private final MerchantRepository merchants;
    private final SettlementAccountRepository accounts;
    private final CustomerRepository customers;
    private final PlanRepository plans;
    private final PaymentLinkRepository links;
    private final MerchantService service;

    public DemoSeed(MerchantRepository merchants, SettlementAccountRepository accounts, CustomerRepository customers,
                    PlanRepository plans, PaymentLinkRepository links, MerchantService service) {
        this.merchants = merchants;
        this.accounts = accounts;
        this.customers = customers;
        this.plans = plans;
        this.links = links;
        this.service = service;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (merchants.count() > 0) return;
        Merchant ada = merchant("MER-100001", "Ada Foods Ltd", "owner@adafoods.demo", "Ada Okafor", "ADAFOODS", null, "Food & Drinks");
        Merchant bolu = merchant("MER-100002", "Bolu Stores", "owner@bolustores.demo", "Bolu Adeyemi", "BOLU2026", ada.getMerchantId(), "Retail");
        account(ada.getMerchantId(), MerchantService.QUICKPAY_BANK_CODE, "QuickPay MFB", "9100000001", "ADA FOODS LTD", true);
        account(bolu.getMerchantId(), "058", "Guaranty Trust Bank", "0123456789", "BOLU ADEYEMI STORES", false);
        for (Merchant m : new Merchant[]{ada, bolu}) {
            service.issueKeys(m.getMerchantId(), "TEST");
            service.issueKeys(m.getMerchantId(), "LIVE");
        }
        customer(ada.getMerchantId(), "Chinedu", "Eze", "chinedu.eze@example.com", "08051112222");
        customer(ada.getMerchantId(), "Funke", "Akin", "funke.akin@example.com", "08053334444");
        customer(bolu.getMerchantId(), "Musa", "Ibrahim", "musa.ibrahim@example.com", "08055556666");
        Plan box = new Plan();
        box.setPlanId("PLN-ADABOX01");
        box.setMerchantId(ada.getMerchantId());
        box.setName("Weekly Meal Box");
        box.setDescription("Fresh meals delivered every week");
        box.setAmount(1_500_000);
        box.setBillingInterval("WEEKLY");
        box.setTotalCharges(null);
        box.setStatus("ACTIVE");
        box.setCreatedAt(Instant.now());
        plans.save(box);
        link(ada.getMerchantId(), "ada-jollof", "Party Jollof Tray", "REUSABLE", 2_500_000L, null);
        link(ada.getMerchantId(), "ada-meal-box", "Weekly Meal Box", "SUBSCRIPTION", 1_500_000L, box.getPlanId());
        link(ada.getMerchantId(), "ada-tips", "Tip the Chef", "REUSABLE", null, null);
        link(bolu.getMerchantId(), "bolu-sneakers", "Sneakers Order", "REUSABLE", 4_500_000L, null);
    }

    private Merchant merchant(String id, String name, String email, String owner, String code, String referredBy, String industry) {
        Merchant m = new Merchant();
        m.setMerchantId(id);
        m.setBusinessName(name);
        m.setBusinessType("REGISTERED_BUSINESS");
        m.setIndustry(industry);
        m.setEmail(email);
        m.setPhone("0803000000" + id.charAt(id.length() - 1));
        m.setOwnerName(owner);
        m.setStatus("ACTIVE");
        m.setKycStatus("APPROVED");
        m.setRcNumber("RC" + Refs.digits(7));
        m.setAddress("12 Admiralty Way, Lekki, Lagos");
        m.setDirectorName(owner);
        m.setDirectorBvnLast4("4821");
        m.setBvnVerified(true);
        m.setCacDocumentName("cac-certificate.pdf");
        m.setKycSubmittedAt(Instant.now());
        m.setKycReviewedAt(Instant.now());
        m.setReferralCode(code);
        m.setReferredBy(referredBy);
        m.setLiveEnabled(true);
        m.setPaymentChannels("CARD,TRANSFER,USSD,WALLET");
        m.setWebhookSecret(Refs.hex(16));
        m.setCreatedAt(Instant.now());
        return merchants.save(m);
    }

    private void account(String mid, String code, String bank, String number, String name, boolean instant) {
        SettlementAccount a = new SettlementAccount();
        a.setMerchantId(mid);
        a.setBankCode(code);
        a.setBankName(bank);
        a.setAccountNumber(number);
        a.setAccountName(name);
        a.setInstant(instant);
        a.setPrimaryAccount(true);
        a.setCreatedAt(Instant.now());
        accounts.save(a);
    }

    private void customer(String mid, String first, String last, String email, String phone) {
        Customer c = new Customer();
        c.setCustomerId("CUS-" + Refs.code(8));
        c.setMerchantId(mid);
        c.setFirstName(first);
        c.setLastName(last);
        c.setEmail(email);
        c.setPhone(phone);
        c.setCreatedAt(Instant.now());
        customers.save(c);
    }

    private void link(String mid, String code, String name, String type, Long amount, String planId) {
        PaymentLink l = new PaymentLink();
        l.setCode(code);
        l.setMerchantId(mid);
        l.setName(name);
        l.setLinkType(type);
        l.setAmount(amount);
        l.setPlanId(planId);
        l.setMode("LIVE");
        l.setStatus("ACTIVE");
        l.setChannels(planId != null ? "CARD" : "CARD,TRANSFER,USSD,WALLET");
        l.setCreatedAt(Instant.now());
        links.save(l);
    }
}
