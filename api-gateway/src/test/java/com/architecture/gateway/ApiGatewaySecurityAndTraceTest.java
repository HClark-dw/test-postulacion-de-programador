package com.architecture.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import com.architecture.common.error.ErrorResponse;
import com.architecture.common.trace.TraceConstants;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("test")
class ApiGatewaySecurityAndTraceTest {

    @Autowired
    private WebTestClient webTestClient;

    @MockBean
    private ReactiveJwtDecoder reactiveJwtDecoder;

    @Test
    void unauthenticatedRequestReturns401JsonWithGeneratedTraceId() {
        webTestClient.get()
                .uri("/api/v1/orders/123")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().exists(TraceConstants.TRACE_ID_HEADER)
                .expectBody(ErrorResponse.class)
                .value(err -> {
                    assertEquals(401, err.status());
                    assertEquals("UNAUTHORIZED", err.code());
                    assertNotNull(err.traceId());
                });
    }

    @Test
    void invalidOrExpiredJwtReturns401JsonWithIncomingTraceId() {
        when(reactiveJwtDecoder.decode(anyString()))
                .thenReturn(Mono.error(new BadJwtException("Token expired")));

        webTestClient.get()
                .uri("/api/v1/orders/123")
                .header("Authorization", "Bearer expired.jwt.token")
                .header(TraceConstants.TRACE_ID_HEADER, "trace-gw-401")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(TraceConstants.TRACE_ID_HEADER, "trace-gw-401")
                .expectBody(ErrorResponse.class)
                .value(err -> {
                    assertEquals(401, err.status());
                    assertEquals("UNAUTHORIZED", err.code());
                    assertEquals("trace-gw-401", err.traceId());
                });
    }

    @Test
    void authenticatedRequestToUnmappedRouteReturns404CanonicalJson() {
        webTestClient.mutateWith(mockJwt())
                .get()
                .uri("/api/v1/unknown-route")
                .header(TraceConstants.TRACE_ID_HEADER, "trace-gw-404")
                .exchange()
                .expectStatus().isNotFound()
                .expectHeader().valueEquals(TraceConstants.TRACE_ID_HEADER, "trace-gw-404")
                .expectBody(ErrorResponse.class)
                .value(err -> {
                    assertEquals(404, err.status());
                    assertEquals("INVALID_REQUEST", err.code());
                    assertEquals("trace-gw-404", err.traceId());
                });
    }

    @Test
    void actuatorHealthIsPublicAndReturnsTraceIdHeader() {
        webTestClient.get()
                .uri("/actuator/health")
                .header(TraceConstants.TRACE_ID_HEADER, "trace-health-01")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(TraceConstants.TRACE_ID_HEADER, "trace-health-01");
    }
}
