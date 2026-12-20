package com.briefready.backend.service;

import com.briefready.backend.dto.response.*;
import com.briefready.backend.enums.RelationType;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Service
public class AnalysisIntegrityService {

    public void validate(AnalysisResponseDTO response) {

        if (response == null) {
            throw new IllegalStateException("AI returned a null response");
        }

        Set<String> allIds = new HashSet<>();
        Set<String> requirementIds = new HashSet<>();
        Map<String, NodeType> graphNodeTypes = new HashMap<>();

        // Validate requirement IDs and collect evidence IDs
        if (response.getRequirements() != null) {
            for (RequirementAnalysisDTO requirement : response.getRequirements()) {

                registerNode(allIds, graphNodeTypes, requirement.getTempId(),
                        NodeType.REQUIREMENT);
                requirementIds.add(requirement.getTempId());

                if (requirement.getEvidence() != null) {
                    for (EvidenceDTO evidence : requirement.getEvidence()) {
                        registerNode(allIds, graphNodeTypes, evidence.getTempId(),
                                NodeType.EVIDENCE);
                    }
                }
            }
        }

        // Validate ambiguity IDs
        if (response.getAmbiguities() != null) {
            for (AmbiguityDTO ambiguity : response.getAmbiguities()) {
                registerNode(allIds, graphNodeTypes, ambiguity.getTempId(),
                        NodeType.CLARIFICATION);
            }
        }

        // Validate missing-decision IDs
        if (response.getMissingDecisions() != null) {
            for (MissingDecisionDTO decision : response.getMissingDecisions()) {
                registerNode(allIds, graphNodeTypes, decision.getTempId(),
                        NodeType.CLARIFICATION);
            }
        }

        // Validate conflict IDs
        if (response.getConflicts() != null) {
            for (ConflictDTO conflict : response.getConflicts()) {
                registerId(allIds, conflict.getTempId());
            }
        }

        // Validate deliverables and their requirement references
        if (response.getSuggestedDeliverables() != null) {
            for (SuggestedDeliverableDTO deliverable :
                    response.getSuggestedDeliverables()) {

                registerId(allIds, deliverable.getTempId());

                if (deliverable.getBasedOn() != null) {
                    for (String requirementId : deliverable.getBasedOn()) {
                        if (!requirementIds.contains(requirementId)) {
                            throw new IllegalStateException(
                                    "Deliverable references unknown requirement: "
                                            + requirementId
                            );
                        }
                    }
                }
            }
        }

        // Validate graph relationships
        if (response.getSuggestedRelationships() != null) {
            for (SuggestedRelationshipDTO relationship :
                    response.getSuggestedRelationships()) {

                if (!allIds.contains(relationship.getSourceTempId())) {
                    throw new IllegalStateException(
                            "Unknown relationship source: "
                                    + relationship.getSourceTempId()
                    );
                }

                if (!allIds.contains(relationship.getTargetTempId())) {
                    throw new IllegalStateException(
                            "Unknown relationship target: "
                                    + relationship.getTargetTempId()
                    );
                }

                NodeType sourceType = graphNodeTypes.get(
                        relationship.getSourceTempId());
                NodeType targetType = graphNodeTypes.get(
                        relationship.getTargetTempId());
                if (sourceType == null || targetType == null) {
                    throw new IllegalStateException(
                            "Relationship references a node that cannot be persisted"
                    );
                }

                RelationType relationType;
                if (relationship.getType() == null
                        || relationship.getType().isBlank()) {
                    throw new IllegalStateException(
                            "Unsupported relationship type: "
                                    + relationship.getType()
                    );
                }
                try {
                    relationType = RelationType.valueOf(relationship.getType());
                } catch (IllegalArgumentException exception) {
                    throw new IllegalStateException(
                            "Unsupported relationship type: "
                                    + relationship.getType()
                    );
                }

                if (!isCompatible(relationType, sourceType, targetType)) {
                    throw new IllegalStateException(
                            "Relationship type " + relationType
                                    + " is incompatible with " + sourceType
                                    + " -> " + targetType
                    );
                }
            }
        }
    }

    private boolean isCompatible(
            RelationType relationType,
            NodeType sourceType,
            NodeType targetType) {

        return switch (relationType) {
            case EXTRACTED_FROM ->
                    sourceType == NodeType.REQUIREMENT
                            && targetType == NodeType.EVIDENCE;
            case CLARIFIED_BY ->
                    sourceType == NodeType.REQUIREMENT
                            && targetType == NodeType.CLARIFICATION;
            case DERIVED_FROM ->
                    sourceType == NodeType.REQUIREMENT;
            case DEPENDS_ON, CONFLICTS_WITH, SUPERSEDES ->
                    sourceType == NodeType.REQUIREMENT
                            && targetType == NodeType.REQUIREMENT;
        };
    }

    private void registerNode(
            Set<String> ids,
            Map<String, NodeType> nodeTypes,
            String id,
            NodeType nodeType) {

        registerId(ids, id);
        nodeTypes.put(id, nodeType);
    }

    private void registerId(Set<String> ids, String id) {

        if (id == null || id.isBlank()) {
            throw new IllegalStateException(
                    "AI returned a missing temporary ID"
            );
        }

        if (!ids.add(id)) {
            throw new IllegalStateException(
                    "Duplicate temporary ID returned by AI: " + id
            );
        }
    }

    private enum NodeType {
        REQUIREMENT,
        EVIDENCE,
        CLARIFICATION
    }
}
