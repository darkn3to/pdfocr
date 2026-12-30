package org.example.app.dto;

public record HealthResponse(String status) {
    public String toJson() {
        return "{\"status\":\"" + status + "\"}";
    }
}
