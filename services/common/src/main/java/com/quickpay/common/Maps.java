package com.quickpay.common;

import java.util.Map;

/** Reading values out of JSON maps from other services and request bodies. */
public final class Maps {
    private Maps() {
    }

    public static String str(Map<String, Object> m, String k) {
        Object v = m == null ? null : m.get(k);
        return v == null ? null : v.toString();
    }

    public static String req(Map<String, Object> m, String k) {
        String v = str(m, k);
        if (v == null || v.isBlank()) throw ApiException.bad(k + " is required");
        return v.trim();
    }

    public static long lng(Map<String, Object> m, String k, long dflt) {
        Object v = m == null ? null : m.get(k);
        if (v == null || v.toString().isBlank()) return dflt;
        if (v instanceof Number n) return n.longValue();
        return Long.parseLong(v.toString().trim());
    }

    public static boolean bool(Map<String, Object> m, String k) {
        Object v = m == null ? null : m.get(k);
        return v != null && Boolean.parseBoolean(v.toString());
    }
}
