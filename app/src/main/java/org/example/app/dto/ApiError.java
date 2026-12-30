package org.example.app.dto;

public record ApiError(String error) {
    public String toJson() {
        return "{\"error\":\"" + error + "\"}";
    }
}
