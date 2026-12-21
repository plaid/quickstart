package com.plaid.quickstart;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.plaid.client.core.ObjectMappers;
import com.plaid.client.core.PlaidClientApiException;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

public class PlaidApiHelper {
    private static final ObjectMapper mapper = ObjectMappers.JSON_MAPPER;

    @SuppressWarnings("unchecked")
    public static <T> T callPlaid(Supplier<T> call) {
        try {
            return call.get();
        } catch (PlaidClientApiException e) {
            Map<String, Object> error = new HashMap<>();
            error.put("status_code", e.statusCode());
            try {
                String errorBody = mapper.writeValueAsString(e.body());
                Map<String, Object> body = mapper.readValue(errorBody, Map.class);
                error.put("error_code", body.getOrDefault("error_code", "UNKNOWN"));
                error.put("error_type", body.getOrDefault("error_type", "API_ERROR"));
                error.put("error_message", body.getOrDefault("error_message", errorBody));
                error.put("display_message", body.get("display_message"));
            } catch (Exception ex) {
                error.put("error_code", "UNKNOWN");
                error.put("error_type", "API_ERROR");
                error.put("error_message", "Unknown error (HTTP " + e.statusCode() + ")");
            }
            Map<String, Object> result = new HashMap<>();
            result.put("error", error);
            throw new PlaidApiException(result, e.statusCode());
        }
    }

    // Wraps an error that didn't come from Plaid, such as a polling timeout, in
    // the same shape so the frontend can show it.
    public static PlaidApiException quickstartError(String message) {
        Map<String, Object> error = new HashMap<>();
        error.put("status_code", 500);
        error.put("error_message", message);
        Map<String, Object> result = new HashMap<>();
        result.put("error", error);
        return new PlaidApiException(result, 500);
    }
}
