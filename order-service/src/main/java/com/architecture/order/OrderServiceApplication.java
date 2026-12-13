package com.architecture.order;

import com.architecture.common.trace.TraceIdUtils;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = {"com.architecture.order", "com.architecture.common"})
public class OrderServiceApplication {

    public static void main(String[] args) {
        TraceIdUtils.enableReactiveMdcPropagation();
        SpringApplication.run(OrderServiceApplication.class, args);
    }
}
