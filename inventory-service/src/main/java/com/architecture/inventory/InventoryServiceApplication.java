package com.architecture.inventory;

import com.architecture.common.trace.TraceIdUtils;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = {"com.architecture.inventory", "com.architecture.common"})
public class InventoryServiceApplication {

    public static void main(String[] args) {
        TraceIdUtils.enableReactiveMdcPropagation();
        SpringApplication.run(InventoryServiceApplication.class, args);
    }
}
