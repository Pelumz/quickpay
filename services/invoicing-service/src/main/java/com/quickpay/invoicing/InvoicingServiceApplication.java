package com.quickpay.invoicing;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = "com.quickpay")
@EntityScan("com.quickpay")
@EnableJpaRepositories("com.quickpay")
@EnableScheduling
public class InvoicingServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(InvoicingServiceApplication.class, args);
    }
}
