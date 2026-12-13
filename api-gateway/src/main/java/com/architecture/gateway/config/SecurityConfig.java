package com.architecture.gateway.config;

import com.architecture.common.error.ErrorCode;
import com.architecture.common.trace.TraceIdUtils;
import com.architecture.gateway.error.GatewayErrorWriter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;

@Slf4j
@Configuration
@EnableWebFluxSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final GatewayErrorWriter errorWriter;

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .authorizeExchange(exchanges -> exchanges
                        .pathMatchers(
                                "/actuator/health/**",
                                "/actuator/info",
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs/**",
                                "/webjars/**",
                                "/order-service/v3/api-docs/**",
                                "/inventory-service/v3/api-docs/**"
                        ).permitAll()
                        .anyExchange().authenticated()
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(Customizer.withDefaults())
                        .authenticationEntryPoint(authenticationEntryPoint())
                        .accessDeniedHandler(accessDeniedHandler())
                )
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint())
                        .accessDeniedHandler(accessDeniedHandler())
                )
                .build();
    }

    @Bean
    public ServerAuthenticationEntryPoint authenticationEntryPoint() {
        return (exchange, authException) -> {
            String traceId = errorWriter.resolveTraceId(exchange);
            TraceIdUtils.withMdc(traceId, () ->
                    log.warn("Unauthorized request to {}: {}",
                            exchange.getRequest().getURI().getRawPath(),
                            authException.getMessage())
            );
            return errorWriter.write(
                    exchange,
                    ErrorCode.UNAUTHORIZED,
                    "Invalid, expired, or missing authentication token"
            );
        };
    }

    @Bean
    public ServerAccessDeniedHandler accessDeniedHandler() {
        return (exchange, deniedException) -> {
            String traceId = errorWriter.resolveTraceId(exchange);
            TraceIdUtils.withMdc(traceId, () ->
                    log.warn("Forbidden request to {}: {}",
                            exchange.getRequest().getURI().getRawPath(),
                            deniedException.getMessage())
            );
            return errorWriter.write(
                    exchange,
                    ErrorCode.FORBIDDEN,
                    "Access denied: insufficient permissions"
            );
        };
    }
}
