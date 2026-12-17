package com.quickpay.identity;

import com.quickpay.common.*;
import com.quickpay.common.events.EventBus;
import com.quickpay.common.events.Topics;
import com.quickpay.identity.domain.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;

@Service
public class MerchantService {
    public static final String QUICKPAY_BANK_CODE = "090999";
    private final MerchantRepository merchants;
    private final SettlementAccountRepository accounts;
    private final ApiKeyRepository keys;
    private final ServiceClient client;
    private final EventBus bus;
    private final Audit audit;
    private final Notify notify;
    private final String adminEmail;

    public MerchantService(MerchantRepository merchants, SettlementAccountRepository accounts, ApiKeyRepository keys,
                           ServiceClient client, EventBus bus, Audit audit, Notify notify,
                           @Value("${QP_ADMIN_EMAIL:admin@quickpay.demo}") String adminEmail) {
        this.merchants = merchants;
        this.accounts = accounts;
        this.keys = keys;
        this.client = client;
        this.bus = bus;
        this.audit = audit;
        this.notify = notify;
        this.adminEmail = adminEmail;
    }

    public Merchant get(String id) {
        return merchants.findById(id).orElseThrow(() -> ApiException.notFound("Merchant not found"));
    }

    @Transactional
    public Map<String, Object> create(Map<String, Object> b) {
        Merchant m = new Merchant();
        String id;
        do {
            id = "MER-" + Refs.digits(6);
        } while (merchants.existsById(id));
        m.setMerchantId(id);
        m.setBusinessName(Maps.req(b, "businessName"));
        m.setBusinessType(Optional.ofNullable(Maps.str(b, "businessType")).orElse("REGISTERED_BUSINESS"));
        m.setEmail(Maps.req(b, "email"));
        m.setPhone(Maps.str(b, "phone"));
        m.setOwnerUserId(Maps.lng(b, "ownerUserId", 0));
        m.setOwnerName((Maps.str(b, "firstName") + " " + Maps.str(b, "lastName")).trim());
        m.setStatus("ACTIVE");
        m.setKycStatus("NOT_STARTED");
        m.setReferralCode(newReferralCode(m.getBusinessName()));
        String ref = Maps.str(b, "referralCode");
        if (ref != null && !ref.isBlank()) {
            merchants.findByReferralCodeIgnoreCase(ref.trim()).ifPresent(r -> m.setReferredBy(r.getMerchantId()));
        }
        m.setPaymentChannels("CARD,TRANSFER,USSD,WALLET");
        m.setWebhookSecret(Refs.hex(16));
        m.setCreatedAt(Instant.now());
        merchants.save(m);
        issueKeys(m.getMerchantId(), "TEST");
        Map<String, Object> ev = new HashMap<>();
        ev.put("merchantId", m.getMerchantId());
        ev.put("businessName", m.getBusinessName());
        ev.put("email", m.getEmail());
        ev.put("ownerName", m.getOwnerName());
        ev.put("ownerUserId", m.getOwnerUserId());
        ev.put("referredBy", m.getReferredBy());
        bus.publish(Topics.MERCHANT, "MERCHANT_CREATED", ev);
        return Map.of("merchantId", m.getMerchantId(), "referralCode", m.getReferralCode());
    }

    private String newReferralCode(String name) {
        String base = name.replaceAll("[^A-Za-z]", "").toUpperCase();
        base = base.length() > 4 ? base.substring(0, 4) : base;
        String code;
        do {
            code = base + Refs.code(4);
        } while (merchants.findByReferralCodeIgnoreCase(code).isPresent());
        return code;
    }

    public Map<String, Object> profile(String merchantId) {
        Merchant m = get(merchantId);
        Map<String, Object> v = Views.merchant(m);
        v.put("settlementAccounts", accounts.findByMerchantIdOrderByIdAsc(merchantId).stream().map(Views::account).toList());
        return v;
    }

    @Transactional
    public Map<String, Object> updateProfile(Principal p, String merchantId, Map<String, Object> b) {
        Merchant m = get(merchantId);
        if (b.containsKey("businessName")) m.setBusinessName(Maps.req(b, "businessName"));
        if (b.containsKey("phone")) m.setPhone(Maps.str(b, "phone"));
        if (b.containsKey("website")) m.setWebsite(Maps.str(b, "website"));
        if (b.containsKey("industry")) m.setIndustry(Maps.str(b, "industry"));
        if (b.containsKey("address")) m.setAddress(Maps.str(b, "address"));
        audit.log(merchantId, p, "PROFILE_UPDATED", "Business profile updated");
        return profile(merchantId);
    }

    @Transactional
    public Map<String, Object> submitKyc(Principal p, String merchantId, Map<String, Object> b) {
        Merchant m = get(merchantId);
        if ("APPROVED".equals(m.getKycStatus())) throw ApiException.bad("KYC is already approved");
        String bvn = Maps.req(b, "directorBvn").replaceAll("\\s", "");
        if (!bvn.matches("\\d{11}")) throw ApiException.bad("BVN must be 11 digits");
        String nin = Maps.str(b, "directorNin");
        if (nin != null && !nin.isBlank() && !nin.replaceAll("\\s", "").matches("\\d{11}")) throw ApiException.bad("NIN must be 11 digits");
        m.setBusinessType(Optional.ofNullable(Maps.str(b, "businessType")).orElse(m.getBusinessType()));
        m.setRcNumber(Maps.str(b, "rcNumber"));
        m.setTin(Maps.str(b, "tin"));
        m.setAddress(Maps.req(b, "address"));
        m.setIndustry(Maps.str(b, "industry"));
        m.setWebsite(Maps.str(b, "website"));
        m.setDirectorName(Maps.req(b, "directorName"));
        m.setDirectorBvnLast4(bvn.substring(7));
        m.setBvnVerified(true);
        if (nin != null && !nin.isBlank()) m.setDirectorNinLast4(nin.replaceAll("\\s", "").substring(7));
        m.setCacDocumentName(Maps.str(b, "cacDocumentName"));
        m.setProofOfAddressName(Maps.str(b, "proofOfAddressName"));
        m.setKycStatus("PENDING");
        m.setKycSubmittedAt(Instant.now());
        m.setKycNote(null);
        audit.log(merchantId, p, "KYC_SUBMITTED", "KYC sent for review");
        notify.email(merchantId, adminEmail, "KYC_REVIEW_NEEDED", "KYC to review: " + m.getBusinessName(),
                m.getBusinessName() + " (" + merchantId + ") submitted KYC.");
        notify.inApp(merchantId, "KYC_SUBMITTED", "KYC submitted", "We are reviewing your documents. This usually takes 24 hours.");
        return profile(merchantId);
    }

    @Transactional
    public Map<String, Object> reviewKyc(Principal admin, String merchantId, boolean approve, String note) {
        Merchant m = get(merchantId);
        if (!"PENDING".equals(m.getKycStatus())) throw ApiException.bad("KYC is not waiting for review (" + m.getKycStatus() + ")");
        m.setKycStatus(approve ? "APPROVED" : "REJECTED");
        m.setKycNote(note);
        m.setKycReviewedAt(Instant.now());
        if (approve) {
            m.setLiveEnabled(true);
            if (keys.findByMerchantIdAndActiveTrue(merchantId).stream().noneMatch(k -> "LIVE".equals(k.getMode()))) {
                issueKeys(merchantId, "LIVE");
            }
        }
        audit.log(merchantId, admin, approve ? "KYC_APPROVED" : "KYC_REJECTED", note == null ? "" : note);
        notify.email(merchantId, m.getEmail(), approve ? "KYC_APPROVED" : "KYC_REJECTED",
                approve ? "You are live on QuickPay" : "We could not approve your KYC",
                approve ? "Your KYC is approved. Live API keys are ready in Settings." : "Reason: " + note);
        notify.inApp(merchantId, "KYC_RESULT", approve ? "KYC approved" : "KYC rejected",
                approve ? "You can now accept live payments." : "Reason: " + note);
        return profile(merchantId);
    }

    @Transactional
    public Map<String, Object> setStatus(String merchantId, String status) {
        Merchant m = get(merchantId);
        m.setStatus(status);
        return Views.merchant(m);
    }

    public List<Map<String, Object>> listAccounts(String merchantId) {
        return accounts.findByMerchantIdOrderByIdAsc(merchantId).stream().map(Views::account).toList();
    }

    @Transactional
    public Map<String, Object> addAccount(Principal p, String merchantId, Map<String, Object> b) {
        String bankCode = Maps.req(b, "bankCode");
        String number = Maps.req(b, "accountNumber");
        if (!number.matches("\\d{10}")) throw ApiException.bad("Account number must be 10 digits");
        Map<String, Object> ne = client.post("payout", "/internal/banks/name-enquiry", Map.of("bankCode", bankCode, "accountNumber", number));
        List<SettlementAccount> existing = accounts.findByMerchantIdOrderByIdAsc(merchantId);
        if (existing.size() >= 3) throw ApiException.bad("You can keep at most 3 settlement accounts");
        SettlementAccount a = new SettlementAccount();
        a.setMerchantId(merchantId);
        a.setBankCode(bankCode);
        a.setBankName((String) ne.get("bankName"));
        a.setAccountNumber(number);
        a.setAccountName((String) ne.get("accountName"));
        a.setInstant(QUICKPAY_BANK_CODE.equals(bankCode));
        a.setPrimaryAccount(existing.isEmpty());
        a.setCreatedAt(Instant.now());
        accounts.save(a);
        audit.log(merchantId, p, "SETTLEMENT_ACCOUNT_ADDED", a.getBankName() + " " + mask(number));
        return Views.account(a);
    }

    @Transactional
    public List<Map<String, Object>> makePrimary(Principal p, String merchantId, Long id) {
        List<SettlementAccount> all = accounts.findByMerchantIdOrderByIdAsc(merchantId);
        SettlementAccount target = all.stream().filter(a -> a.getId().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.notFound("Account not found"));
        all.forEach(a -> a.setPrimaryAccount(a == target));
        audit.log(merchantId, p, "SETTLEMENT_ACCOUNT_PRIMARY", target.getBankName() + " " + mask(target.getAccountNumber()));
        return all.stream().map(Views::account).toList();
    }

    @Transactional
    public void deleteAccount(Principal p, String merchantId, Long id) {
        SettlementAccount a = accounts.findById(id).filter(x -> x.getMerchantId().equals(merchantId))
                .orElseThrow(() -> ApiException.notFound("Account not found"));
        if (a.isPrimaryAccount()) throw ApiException.bad("Make another account primary first");
        accounts.delete(a);
        audit.log(merchantId, p, "SETTLEMENT_ACCOUNT_REMOVED", a.getBankName() + " " + mask(a.getAccountNumber()));
    }

    public List<Map<String, Object>> listKeys(String merchantId) {
        return keys.findByMerchantIdAndActiveTrue(merchantId).stream().map(k -> {
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("mode", k.getMode());
            v.put("publicKey", k.getPublicKey());
            v.put("secretKey", "sk_" + k.getMode().toLowerCase() + "_••••••••" + k.getSecretLast4());
            v.put("createdAt", Views.s(k.getCreatedAt()));
            return v;
        }).toList();
    }

    @Transactional
    public Map<String, Object> regenerate(Principal p, String merchantId, String mode) {
        Merchant m = get(merchantId);
        if ("LIVE".equals(mode) && !m.isLiveEnabled()) throw ApiException.forbidden("Complete KYC before using live keys");
        keys.findByMerchantIdAndActiveTrue(merchantId).stream().filter(k -> k.getMode().equals(mode)).forEach(k -> k.setActive(false));
        Map<String, Object> out = issueKeys(merchantId, mode);
        audit.log(merchantId, p, "API_KEYS_REGENERATED", mode + " keys regenerated");
        return out;
    }

    Map<String, Object> issueKeys(String merchantId, String mode) {
        String lower = mode.toLowerCase();
        String secret = "sk_" + lower + "_" + Refs.hex(20);
        ApiKey k = new ApiKey();
        k.setMerchantId(merchantId);
        k.setMode(mode);
        k.setPublicKey("pk_" + lower + "_" + Refs.hex(12));
        k.setSecretHash(sha256(secret));
        k.setSecretLast4(secret.substring(secret.length() - 4));
        k.setActive(true);
        k.setCreatedAt(Instant.now());
        keys.save(k);
        return Map.of("mode", mode, "publicKey", k.getPublicKey(), "secretKey", secret,
                "note", "Copy the secret key now. QuickPay only stores a hash of it.");
    }

    public Map<String, Object> verifyKey(String secretOrPublic) {
        Optional<ApiKey> k = secretOrPublic.startsWith("pk_")
                ? keys.findByPublicKeyAndActiveTrue(secretOrPublic)
                : keys.findBySecretHashAndActiveTrue(sha256(secretOrPublic));
        ApiKey key = k.orElseThrow(() -> ApiException.unauthorized("Invalid API key"));
        Merchant m = get(key.getMerchantId());
        if (!"ACTIVE".equals(m.getStatus())) throw ApiException.forbidden("Merchant account is not active");
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("merchantId", m.getMerchantId());
        v.put("businessName", m.getBusinessName());
        v.put("mode", key.getMode());
        v.put("keyType", secretOrPublic.startsWith("pk_") ? "PUBLIC" : "SECRET");
        v.put("ipAllowlist", Views.ips(m.getIpAllowlist()).stream().map(x -> x.get("ip")).toList());
        return v;
    }

    @Transactional
    public Map<String, Object> updateWebhooks(Principal p, String merchantId, Map<String, Object> b) {
        Merchant m = get(merchantId);
        m.setCallbackUrl(Maps.str(b, "callbackUrl"));
        m.setWebhookUrl(Maps.str(b, "webhookUrl"));
        audit.log(merchantId, p, "WEBHOOKS_UPDATED", "Callback / webhook URLs changed");
        return Views.merchant(m);
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> updateIps(Principal p, String merchantId, Map<String, Object> b) {
        Merchant m = get(merchantId);
        List<Map<String, Object>> ips = (List<Map<String, Object>>) b.getOrDefault("ips", List.of());
        if (ips.size() > 2) throw ApiException.bad("You can whitelist at most 2 server IP addresses");
        StringBuilder sb = new StringBuilder();
        for (Map<String, Object> x : ips) {
            String ip = Maps.req(x, "ip");
            if (!ip.matches("^(\\d{1,3}\\.){3}\\d{1,3}$")) throw ApiException.bad("Not a valid IPv4 address: " + ip);
            String label = Optional.ofNullable(Maps.str(x, "label")).orElse("").replace("|", " ").replace(";", " ");
            sb.append(ip).append('|').append(label).append(';');
        }
        m.setIpAllowlist(sb.toString());
        audit.log(merchantId, p, "IP_ALLOWLIST_UPDATED", ips.size() + " IP(s) on the API allowlist");
        return Views.merchant(m);
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> updateChannels(Principal p, String merchantId, Map<String, Object> b) {
        Merchant m = get(merchantId);
        List<String> ch = (List<String>) b.getOrDefault("channels", List.of());
        if (ch.isEmpty()) throw ApiException.bad("Keep at least one payment option on");
        m.setPaymentChannels(String.join(",", ch));
        audit.log(merchantId, p, "PAYMENT_OPTIONS_UPDATED", String.join(", ", ch));
        return Views.merchant(m);
    }

    public Map<String, Object> referral(String merchantId) {
        Merchant m = get(merchantId);
        List<Map<String, Object>> referred = merchants.findByReferredBy(merchantId).stream().map(r -> {
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("merchantId", r.getMerchantId());
            v.put("businessName", r.getBusinessName());
            v.put("kycStatus", r.getKycStatus());
            v.put("joinedAt", Views.s(r.getCreatedAt()));
            return v;
        }).toList();
        return Map.of("referralCode", m.getReferralCode(), "referred", referred);
    }

    public Map<String, Object> internalView(String merchantId) {
        Merchant m = get(merchantId);
        Map<String, Object> v = Views.merchant(m);
        v.put("webhookSecret", m.getWebhookSecret());
        accounts.findFirstByMerchantIdAndPrimaryAccountTrue(merchantId).ifPresent(a -> v.put("primarySettlementAccount", Views.account(a)));
        return v;
    }

    public List<Map<String, Object>> all() {
        return merchants.findAllByOrderByCreatedAtDesc().stream().map(Views::merchant).toList();
    }

    static String sha256(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String mask(String n) {
        return n == null || n.length() < 4 ? n : "******" + n.substring(n.length() - 4);
    }
}
