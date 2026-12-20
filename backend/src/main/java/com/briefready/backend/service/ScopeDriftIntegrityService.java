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

@Service
public class ScopeDriftIntegrityService {

    public void validate(
            ScopeDriftResponseDTO response,
            Set<UUID> approvedRequirementIds) {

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

            if (changeType != ScopeChangeType.NEW
                    && change.getAffectedRequirementIds().size() != 1) {
                throw invalidChange();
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
