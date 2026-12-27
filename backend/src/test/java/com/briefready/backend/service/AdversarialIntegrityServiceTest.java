package com.briefready.backend.service;

import com.briefready.backend.dto.response.AdversarialAiFindingDTO;
import com.briefready.backend.dto.response.AdversarialAiResponseDTO;
import com.briefready.backend.exception.InvalidAiResponseException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AdversarialIntegrityServiceTest {
    private final AdversarialIntegrityService service = new AdversarialIntegrityService();

    @Test
    void validatesContextAndDerivesPriorityFromSeverityAndLikelihood() {
        UUID requirementId = UUID.randomUUID();
        var input = finding(requirementId, "Approved payment requirement.", "LOW");
        var response = service.validate(new AdversarialAiResponseDTO(List.of(input)),
                Set.of(requirementId), Set.of("Approved payment requirement."));
        assertEquals("MEDIUM", response.findings().getFirst().priority());
    }

    @Test
    void rejectsUnknownRequirementAndInventedEvidence() {
        var input = finding(UUID.randomUUID(), "not in context", "CRITICAL");
        assertThrows(InvalidAiResponseException.class, () -> service.validate(
                new AdversarialAiResponseDTO(List.of(input)), Set.of(), Set.of("Known source")));
    }

    private AdversarialAiFindingDTO finding(UUID requirementId, String evidence, String priority) {
        return new AdversarialAiFindingDTO("AF1", "SECURITY", "Access risk",
                "A user may access another account.", List.of(requirementId), List.of(evidence),
                "HIGH", "LOW", 0.8, priority, "CONDITIONAL", List.of("Account IDs are guessable."),
                List.of("How are account IDs protected?"), "Enforce per-project authorization.", "OPEN");
    }
}
