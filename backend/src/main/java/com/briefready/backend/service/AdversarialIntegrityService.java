package com.briefready.backend.service;

import com.briefready.backend.dto.response.AdversarialAiFindingDTO;
import com.briefready.backend.dto.response.AdversarialAiResponseDTO;
import com.briefready.backend.exception.InvalidAiResponseException;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class AdversarialIntegrityService {
    private static final Set<String> ANALYSTS = Set.of("EDGE_CASE", "SECURITY", "FAILURE", "FEASIBILITY");
    private static final Set<String> LEVELS = Set.of("LOW", "MEDIUM", "HIGH");

    public AdversarialAiResponseDTO validate(
            AdversarialAiResponseDTO response, Set<UUID> requirementIds,
            Set<String> contextText) {
        if (response == null || response.findings() == null) throw invalid();
        Set<String> tempIds = new HashSet<>();
        List<AdversarialAiFindingDTO> validated = new ArrayList<>();
        for (AdversarialAiFindingDTO finding : response.findings()) {
            if (finding == null || blank(finding.tempId()) || !tempIds.add(finding.tempId())
                    || finding.analyst() == null || !ANALYSTS.contains(finding.analyst()) || blank(finding.title())
                    || blank(finding.failureScenario()) || blank(finding.suggestedMitigation())
                    || finding.affectedRequirementIds() == null || finding.evidence() == null
                    || finding.assumptions() == null || finding.openQuestions() == null
                    || finding.severity() == null || !LEVELS.contains(finding.severity())
                    || finding.likelihood() == null || !LEVELS.contains(finding.likelihood())
                    || finding.confidence() == null || !Double.isFinite(finding.confidence())
                    || finding.confidence() < 0 || finding.confidence() > 1
                    || finding.riskBasis() == null
                    || !Set.of("CONFIRMED", "CONDITIONAL", "UNSPECIFIED").contains(finding.riskBasis())
                    || !"OPEN".equals(finding.status())) throw invalid();
            if (!requirementIds.containsAll(finding.affectedRequirementIds())
                    || new HashSet<>(finding.affectedRequirementIds()).size()
                    != finding.affectedRequirementIds().size()
                    || finding.evidence().stream().anyMatch(item -> !contextText.contains(item))) {
                throw invalid();
            }
            validated.add(new AdversarialAiFindingDTO(finding.tempId(), finding.analyst(),
                    finding.title(), finding.failureScenario(), finding.affectedRequirementIds(),
                    finding.evidence(), finding.severity(), finding.likelihood(), finding.confidence(),
                    derivePriority(finding.severity(), finding.likelihood()), finding.riskBasis(),
                    finding.assumptions(), finding.openQuestions(), finding.suggestedMitigation(),
                    finding.status()));
        }
        return new AdversarialAiResponseDTO(List.copyOf(validated));
    }

    public String derivePriority(String severity, String likelihood) {
        return switch (severity + ":" + likelihood) {
            case "HIGH:HIGH" -> "CRITICAL";
            case "HIGH:MEDIUM", "MEDIUM:HIGH" -> "HIGH";
            case "HIGH:LOW", "LOW:HIGH" -> "MEDIUM";
            case "MEDIUM:MEDIUM" -> "MEDIUM";
            case "MEDIUM:LOW", "LOW:MEDIUM", "LOW:LOW" -> "LOW";
            default -> throw invalid();
        };
    }

    private boolean blank(String value) { return value == null || value.isBlank(); }
    private InvalidAiResponseException invalid() {
        return new InvalidAiResponseException("AI returned an invalid adversarial finding");
    }
}
