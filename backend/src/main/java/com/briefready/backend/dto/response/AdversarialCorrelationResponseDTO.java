package com.briefready.backend.dto.response;
import java.util.List;
public record AdversarialCorrelationResponseDTO(List<Relationship> relationships) {
    public record Relationship(String leftId, String rightId, String type, String reason) {}
}
