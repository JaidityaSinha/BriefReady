package com.briefready.backend.service;

import com.briefready.backend.dto.response.ScopeDriftChangeDTO;
import com.briefready.backend.dto.response.ScopeDriftResponseDTO;
import com.briefready.backend.enums.ScopeChangeType;
import com.briefready.backend.enums.ScopeImpact;
import com.briefready.backend.exception.InvalidAiResponseException;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class ScopeDriftIntegrityService {

    private static final Pattern EXPLICIT_REMOVAL = Pattern.compile(
            "\\b(remove|removed|delete|deleted|withdraw|withdrawn|drop|dropped|"
                    + "discontinue|discontinued|eliminate|eliminated|retire|retired|"
                    + "no longer need|no longer want|no longer support|stop supporting|"
                    + "stop using|do not use|don't use)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern REPLACEMENT = Pattern.compile(
            "\\b(replace|replacing|replaced|instead of|rather than|switch(?:ing)? "
                    + "(?:from )?|change .{1,80} to)\\b",
            Pattern.CASE_INSENSITIVE);

    public void validate(
            ScopeDriftResponseDTO response,
            Set<UUID> approvedRequirementIds) {
        validate(response, approvedRequirementIds, null);
    }

    public void validate(
            ScopeDriftResponseDTO response,
            Set<UUID> approvedRequirementIds,
            String newClientRequest) {

        if (response == null || response.getChanges() == null) {
            throw new InvalidAiResponseException(
                    "AI returned a missing scope changes collection");
        }

        Set<String> temporaryIds = new HashSet<>();
        for (ScopeDriftChangeDTO change : response.getChanges()) {
            if (change == null
                    || blank(change.getTempId())
                    || !temporaryIds.add(change.getTempId())
                    || blank(change.getTitle())
                    || change.getTitle().length() > 200
                    || blank(change.getDescription())
                    || blank(change.getReason())
                    || change.getConfidence() == null
                    || !Double.isFinite(change.getConfidence())
                    || change.getConfidence() < 0.0
                    || change.getConfidence() > 1.0
                    || change.getAffectedRequirementIds() == null
                    || change.getEvidence() == null
                    || change.getEvidence().isEmpty()) {
                throw invalidChange();
            }

            ScopeChangeType changeType;
            try {
                changeType = ScopeChangeType.valueOf(change.getChangeType());
                ScopeImpact.valueOf(change.getImpact());
            } catch (IllegalArgumentException | NullPointerException exception) {
                throw invalidChange();
            }

            if (changeType == ScopeChangeType.NEW
                    && !change.getAffectedRequirementIds().isEmpty()) {
                throw invalidChange();
            }
            if (changeType != ScopeChangeType.NEW
                    && changeType != ScopeChangeType.NEEDS_CLARIFICATION
                    && change.getAffectedRequirementIds().isEmpty()) throw invalidChange();

            String evidence = change.getEvidence().stream()
                    .map(item -> item.getText() == null ? "" : item.getText())
                    .collect(java.util.stream.Collectors.joining(" "));
            boolean replacement = REPLACEMENT.matcher(evidence).find();
            if (newClientRequest != null && change.getEvidence().stream()
                    .anyMatch(item -> item.getText() == null || item.getText().isBlank()
                            || !newClientRequest.contains(item.getText()))) {
                throw invalidChange();
            }
            if (changeType == ScopeChangeType.REMOVED) {
                if (replacement) {
                    change.setChangeType(ScopeChangeType.MODIFIED.name());
                } else if (!EXPLICIT_REMOVAL.matcher(evidence).find()) {
                    throw invalidChange();
                }
            } else if (changeType == ScopeChangeType.CONFLICTING && replacement) {
                change.setChangeType(ScopeChangeType.MODIFIED.name());
            }

            Set<UUID> seenRequirementIds = new HashSet<>();
            for (String id : change.getAffectedRequirementIds()) {
                UUID requirementId;
                try {
                    requirementId = UUID.fromString(id);
                } catch (IllegalArgumentException | NullPointerException exception) {
                    throw invalidChange();
                }
                if (!approvedRequirementIds.contains(requirementId)
                        || !seenRequirementIds.add(requirementId)) {
                    throw invalidChange();
                }
            }
        }
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private InvalidAiResponseException invalidChange() {
        return new InvalidAiResponseException(
                "AI returned an invalid scope change");
    }
}
