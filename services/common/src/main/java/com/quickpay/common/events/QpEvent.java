package com.quickpay.common.events;

import java.util.Map;

public record QpEvent(String id, String topic, String type, String source, Map<String, Object> data, String createdAt) {
}
