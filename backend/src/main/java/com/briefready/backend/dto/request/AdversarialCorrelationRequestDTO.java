package com.briefready.backend.dto.request;
import java.util.List;
public record AdversarialCorrelationRequestDTO(List<FindingCandidate> findings) {
    public record FindingCandidate(String id, String title, String failureScenario, List<String> affectedRequirementIds) {}
}
