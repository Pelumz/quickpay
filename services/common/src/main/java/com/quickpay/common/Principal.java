package com.quickpay.common;

public record Principal(Long userId, String email, String name, String role, String merchantId, String teamRole) {
    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }
}
