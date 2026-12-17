package com.quickpay.common;

import jakarta.servlet.http.HttpServletRequest;

public final class Auth {
    private Auth() {
    }

    public static Principal user(HttpServletRequest req) {
        Object p = req.getAttribute(AuthFilter.ATTR);
        if (p == null) throw ApiException.unauthorized("Please sign in again");
        return (Principal) p;
    }

    public static Principal admin(HttpServletRequest req) {
        Principal p = user(req);
        if (!p.isAdmin()) throw ApiException.forbidden("Admin only");
        return p;
    }

    /** Merchant id of the signed-in merchant user. Admins may act for a merchant with ?merchantId=. */
    public static String merchantId(HttpServletRequest req) {
        Principal p = user(req);
        if (p.isAdmin()) {
            String m = req.getParameter("merchantId");
            if (m == null || m.isBlank()) throw ApiException.bad("merchantId is required for admin");
            return m;
        }
        if (p.merchantId() == null) throw ApiException.forbidden("No merchant on this account");
        return p.merchantId();
    }

    public static void requireTeamRole(HttpServletRequest req, String... allowed) {
        Principal p = user(req);
        if (p.isAdmin()) return;
        for (String a : allowed) if (a.equals(p.teamRole())) return;
        throw ApiException.forbidden("Your team role (" + p.teamRole() + ") cannot do this");
    }
}
