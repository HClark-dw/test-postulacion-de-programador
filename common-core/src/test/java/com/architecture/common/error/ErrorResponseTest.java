package com.architecture.common.error;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;

class ErrorResponseTest {

    @Test
    void serializesRequiredFieldsWithIsoTimestamp() throws Exception {
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        ErrorResponse response = ErrorResponse.of(ErrorCode.STOCK_INSUFFICIENT, "Not enough stock", "trace-001");

        String json = mapper.writeValueAsString(response);

        assertEquals(409, response.status());
        assertEquals("STOCK_INSUFFICIENT", response.code());
        assertEquals("trace-001", response.traceId());
        assertNotNull(response.timestamp());
        assertTrue(json.contains("\"code\":\"STOCK_INSUFFICIENT\""));
        assertTrue(json.contains("\"traceId\":\"trace-001\""));
        assertTrue(json.contains("\"status\":409"));
    }

    @Test
    void defaultsBlankTraceIdToNotAvailable() {
        ErrorResponse response = ErrorResponse.of(ErrorCode.INTERNAL_ERROR, "Unexpected error", "  ");
        assertEquals("N/A", response.traceId());
    }
}
