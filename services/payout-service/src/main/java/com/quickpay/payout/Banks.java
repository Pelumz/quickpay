package com.quickpay.payout;

import com.quickpay.common.ApiException;
import com.quickpay.common.ServiceClient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Bank list and NIP name enquiry. Outside QuickPay MFB the switch is simulated (no real NIBSS link on the demo). */
final class Banks {
    static final Map<String, String> LIST = new LinkedHashMap<>();
    static final Map<String, String> DIRECTORY = Map.of(
            "090999:9100000001", "ADA FOODS LTD",
            "058:0123456789", "BOLU ADEYEMI STORES",
            "044:0690000031", "CHINEDU EZE",
            "057:2081234567", "FUNKE AKINWALE",
            "033:2001234567", "MUSA IBRAHIM");

    static {
        LIST.put("090999", "QuickPay MFB");
        LIST.put("044", "Access Bank");
        LIST.put("023", "Citibank Nigeria");
        LIST.put("050", "Ecobank Nigeria");
        LIST.put("070", "Fidelity Bank");
        LIST.put("011", "First Bank of Nigeria");
        LIST.put("214", "First City Monument Bank");
        LIST.put("058", "Guaranty Trust Bank");
        LIST.put("030", "Heritage Bank");
        LIST.put("082", "Keystone Bank");
        LIST.put("090267", "Kuda MFB");
        LIST.put("100004", "OPay");
        LIST.put("100033", "PalmPay");
        LIST.put("076", "Polaris Bank");
        LIST.put("221", "Stanbic IBTC Bank");
        LIST.put("232", "Sterling Bank");
        LIST.put("032", "Union Bank of Nigeria");
        LIST.put("033", "United Bank for Africa");
        LIST.put("215", "Unity Bank");
        LIST.put("035", "Wema Bank");
        LIST.put("057", "Zenith Bank");
    }

    private Banks() {
    }

    static List<Map<String, Object>> list() {
        return LIST.entrySet().stream().map(e -> Map.<String, Object>of("code", e.getKey(), "name", e.getValue())).toList();
    }

    static Map<String, Object> enquire(ServiceClient client, String bankCode, String account) {
        String bank = LIST.get(bankCode);
        if (bank == null) throw ApiException.bad("Unknown bank code " + bankCode);
        if (account == null || !account.matches("\\d{10}")) throw ApiException.bad("Account number must be 10 digits");
        String name = DIRECTORY.get(bankCode + ":" + account);
        if (name == null && "090999".equals(bankCode)) {
            try {
                name = (String) client.get("va", "/internal/accounts/" + account).get("accountName");
            } catch (Exception ignored) {
            }
        }
        if (name == null) {
            if (account.endsWith("0000")) throw ApiException.bad("Account not found at " + bank);
            String[] first = {"ADEBAYO", "CHIOMA", "EMEKA", "FATIMA", "IFEOMA", "KUNLE", "NGOZI", "SEUN", "TOBI", "YUSUF"};
            String[] last = {"OKONKWO", "BALOGUN", "NWOSU", "ABUBAKAR", "OLADIPO", "EKE", "LAWAL", "OBI", "BELLO", "ADEWALE"};
            int h = Math.abs(account.hashCode());
            name = first[h % 10] + " " + last[(h / 10) % 10];
        }
        return Map.of("bankCode", bankCode, "bankName", bank, "accountNumber", account, "accountName", name, "sessionId", session());
    }

    static String session() {
        StringBuilder sb = new StringBuilder("090999");
        sb.append(java.time.format.DateTimeFormatter.ofPattern("yyMMddHHmmss").format(java.time.LocalDateTime.now()));
        while (sb.length() < 30) sb.append((int) (Math.random() * 10));
        return sb.toString();
    }

    /** NIP charges (CBN bands). Free inside QuickPay MFB. */
    static long fee(String bankCode, long amount) {
        if ("090999".equals(bankCode)) return 0;
        if (amount <= 500_000) return 1_075;
        if (amount <= 5_000_000) return 2_688;
        return 5_375;
    }
}
