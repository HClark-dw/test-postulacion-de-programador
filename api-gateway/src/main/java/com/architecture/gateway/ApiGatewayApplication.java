package com.architecture.gateway;

import com.architecture.common.trace.TraceIdUtils;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class ApiGatewayApplication {

    public static void main(String[] args) {
        TraceIdUtils.enableReactiveMdcPropagation();
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
