package com.briefready.backend.service;

import com.briefready.backend.dto.response.ScopeDriftChangeDTO;
import com.briefready.backend.dto.response.ScopeDriftResponseDTO;
import com.briefready.backend.dto.response.EvidenceDTO;
import com.briefready.backend.exception.InvalidAiResponseException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ScopeDriftIntegrityServiceTest {

    private final ScopeDriftIntegrityService service =
            new ScopeDriftIntegrityService();

    @Test
    void acceptsValidNewChangeWithoutRequirementReferences() {
        ScopeDriftResponseDTO response = new ScopeDriftResponseDTO(List.of(
                change("SD1", "NEW", List.of())));

        assertDoesNotThrow(() -> service.validate(response, Set.of()));
    }

    @Test
    void rejectsUnknownRequirementReferences() {
        ScopeDriftResponseDTO response = new ScopeDriftResponseDTO(List.of(
                change("SD1", "MODIFIED", List.of(UUID.randomUUID().toString()))));

        assertThrows(InvalidAiResponseException.class,
                () -> service.validate(response, Set.of(UUID.randomUUID())));
    }

    @Test
    void rejectsNonNewChangeWithoutAffectedRequirement() {
        ScopeDriftResponseDTO response = new ScopeDriftResponseDTO(List.of(
                change("SD1", "REMOVED", List.of())));

        assertThrows(InvalidAiResponseException.class,
                () -> service.validate(response, Set.of()));
    }

    @Test
    void acceptsManyToManyRequirementMatches() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        ScopeDriftResponseDTO response = new ScopeDriftResponseDTO(List.of(
                change("SD1", "MODIFIED", List.of(first.toString(), second.toString()))));

        assertDoesNotThrow(() -> service.validate(response, Set.of(first, second)));
    }

    @Test
    void removalRequiresExplicitWithdrawalEvidence() {
        UUID requirementId = UUID.randomUUID();
        ScopeDriftResponseDTO response = new ScopeDriftResponseDTO(List.of(
                change("SD1", "REMOVED", List.of(requirementId.toString()))));

        assertThrows(InvalidAiResponseException.class,
                () -> service.validate(response, Set.of(requirementId), "This feature was not mentioned."));
    }

    @Test
    void clearReplacementIsDeterministicallyClassifiedAsModified() {
        UUID requirementId = UUID.randomUUID();
        ScopeDriftChangeDTO replacement = change(
                "SD1", "CONFLICTING", List.of(requirementId.toString()));
        replacement.getEvidence().get(0).setText("Replace Razorpay with Stripe.");
        ScopeDriftResponseDTO response = new ScopeDriftResponseDTO(List.of(replacement));

        service.validate(response, Set.of(requirementId), "Replace Razorpay with Stripe.");

        assertEquals("MODIFIED", replacement.getChangeType());
    }

    @Test
    void explicitWithdrawalIsAcceptedAndReplacementCannotRemainRemoved() {
        UUID requirementId = UUID.randomUUID();
        ScopeDriftChangeDTO removed = change(
                "SD1", "REMOVED", List.of(requirementId.toString()));
        removed.getEvidence().get(0).setText("Remove the old payment integration.");
        ScopeDriftResponseDTO response = new ScopeDriftResponseDTO(List.of(removed));

        service.validate(response, Set.of(requirementId), "Remove the old payment integration.");
        assertEquals("REMOVED", removed.getChangeType());

        ScopeDriftChangeDTO replaced = change(
                "SD2", "REMOVED", List.of(requirementId.toString()));
        replaced.getEvidence().get(0).setText("Replace Razorpay with Stripe.");
        service.validate(new ScopeDriftResponseDTO(List.of(replaced)), Set.of(requirementId),
                "Replace Razorpay with Stripe.");
        assertEquals("MODIFIED", replaced.getChangeType());
    }

    @Test
    void clarificationCanPreserveAnUncertainCandidateSet() {
        UUID candidateId = UUID.randomUUID();
        ScopeDriftResponseDTO response = new ScopeDriftResponseDTO(List.of(
                change("SD1", "NEEDS_CLARIFICATION", List.of(candidateId.toString()))));

        assertDoesNotThrow(() -> service.validate(response, Set.of(candidateId)));
    }

    private ScopeDriftChangeDTO change(
            String tempId, String type, List<String> requirementIds) {
        return ScopeDriftChangeDTO.builder()
                .tempId(tempId)
                .title("Dashboard")
                .changeType(type)
                .description("Add an analytics dashboard.")
                .affectedRequirementIds(requirementIds)
                .impact("MEDIUM")
                .reason("This was not part of the approved scope.")
                .confidence(0.8)
                .evidence(List.of(EvidenceDTO.builder()
                        .text("Add an analytics dashboard.")
                        .startOffset(0)
                        .endOffset(27)
                        .build()))
                .build();
    }
}
