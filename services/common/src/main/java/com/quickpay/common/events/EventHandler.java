package com.quickpay.common.events;

import java.util.Set;

public interface EventHandler {
    Set<String> topics();

    void handle(QpEvent event);
}
