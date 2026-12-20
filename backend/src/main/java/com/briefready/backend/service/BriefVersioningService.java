package com.briefready.backend.service;

import com.briefready.backend.entity.*;
import com.briefready.backend.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class BriefVersioningService {

    private final RequirementRepository requirementRepository;
    private final EvidenceRepository evidenceRepository;
    private final ClarificationRepository clarificationRepository;
    private final DecisionRepository decisionRepository;
    private final RequirementRelationRepository relationRepository;
    private final BriefVersionRepository briefVersionRepository;
    private final ObjectMapper objectMapper;

    public BriefVersioningService(
            RequirementRepository requirementRepository,
            EvidenceRepository evidenceRepository,
            ClarificationRepository clarificationRepository,
            DecisionRepository decisionRepository,
            RequirementRelationRepository relationRepository,
            BriefVersionRepository briefVersionRepository,
            ObjectMapper objectMapper) {
        this.requirementRepository = requirementRepository;
        this.evidenceRepository = evidenceRepository;
        this.clarificationRepository = clarificationRepository;
        this.decisionRepository = decisionRepository;
        this.relationRepository = relationRepository;
        this.briefVersionRepository = briefVersionRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public BriefVersion createNextVersion(Project project, String changeSummary) {
        List<BriefVersion> versions = briefVersionRepository
                .findByProjectIdOrderByVersionNumberDesc(project.getId());
        BriefVersion previous = versions.isEmpty() ? null : versions.get(0);
        JsonNode previousSnapshot = readPreviousSnapshot(previous);
        Map<String, Object> snapshot = buildSnapshot(project, previousSnapshot);

        String serializedSnapshot;
        try {
            serializedSnapshot = objectMapper.writeValueAsString(snapshot);
        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "Could not serialize brief version snapshot", exception);
        }

        BriefVersion version = BriefVersion.builder()
                .project(project)
                .versionNumber(previous == null
                        ? 1 : previous.getVersionNumber() + 1)
                .snapshot(serializedSnapshot)
                .changeSummary(truncateCodePoints(changeSummary, 500))
                .build();
        return briefVersionRepository.save(version);
    }

    private JsonNode readPreviousSnapshot(BriefVersion previous) {
        if (previous == null) {
            return null;
        }
        try {
            return objectMapper.readTree(previous.getSnapshot());
        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "Stored brief version contains invalid JSON", exception);
        }
    }

    private Map<String, Object> buildSnapshot(
            Project project, JsonNode previousSnapshot) {

        UUID projectId = project.getId();
        List<Evidence> evidence = evidenceRepository.findByProjectId(projectId);
        List<Requirement> requirements = requirementRepository
                .findByProjectId(projectId);
        Map<UUID, List<Evidence>> evidenceByRequirement = evidence.stream()
                .filter(item -> item.getRequirement() != null)
                .collect(Collectors.groupingBy(
                        item -> item.getRequirement().getId()));

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("projectId", projectId);
        snapshot.put("projectName", project.getName());
        snapshot.put("originalRequest", project.getOriginalRequest());
        snapshot.put("projectOverview", previousSnapshot != null
                && previousSnapshot.has("projectOverview")
                ? previousSnapshot.get("projectOverview") : project.getName());
        snapshot.put("requirements", requirements.stream()
                .map(requirement -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", requirement.getId());
                    item.put("title", requirement.getTitle());
                    item.put("description", requirement.getDescription());
                    item.put("status", requirement.getStatus());
                    item.put("approvalStatus", requirement.getApprovalStatus());
                    item.put("sourceText", requirement.getSourceText());
                    item.put("evidence", evidenceByRequirement
                            .getOrDefault(requirement.getId(), List.of()).stream()
                            .map(record -> evidenceSnapshot(record))
                            .toList());
                    return item;
                })
                .toList());
        snapshot.put("clarifications", clarificationRepository
                .findByProjectId(projectId).stream()
                .map(clarification -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", clarification.getId());
                    item.put("question", clarification.getQuestion());
                    item.put("context", clarification.getContext());
                    item.put("answer", clarification.getAnswer());
                    item.put("status", clarification.getStatus());
                    item.put("requirementId",
                            clarification.getRequirement() == null
                                    ? null : clarification.getRequirement().getId());
                    return item;
                })
                .toList());
        snapshot.put("decisions", decisionRepository.findByProjectId(projectId)
                .stream()
                .map(decision -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", decision.getId());
                    item.put("clarificationId",
                            decision.getClarification() == null
                                    ? null : decision.getClarification().getId());
                    item.put("decisionText", decision.getDecisionText());
                    item.put("approvalStatus", decision.getApprovalStatus());
                    item.put("createdAt", decision.getCreatedAt());
                    return item;
                })
                .toList());
        snapshot.put("conflicts", previousSnapshot != null
                && previousSnapshot.has("conflicts")
                ? previousSnapshot.get("conflicts") : List.of());
        snapshot.put("suggestedDeliverables", suggestedDeliverables(
                previousSnapshot, requirements.stream()
                        .map(Requirement::getId)
                        .collect(Collectors.toSet())));
        snapshot.put("relationships", relationRepository.findByProjectId(projectId)
                .stream()
                .map(relation -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", relation.getId());
                    item.put("sourceNodeId", relation.getSourceNodeId());
                    item.put("sourceNodeType", relation.getSourceNodeType());
                    item.put("targetNodeId", relation.getTargetNodeId());
                    item.put("targetNodeType", relation.getTargetNodeType());
                    item.put("relationType", relation.getRelationType());
                    item.put("reason", relation.getReason());
                    return item;
                })
                .toList());
        return snapshot;
    }

    private Map<String, Object> evidenceSnapshot(Evidence evidence) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", evidence.getId());
        item.put("sourceText", evidence.getSourceText());
        item.put("startOffset", evidence.getStartOffset());
        item.put("endOffset", evidence.getEndOffset());
        return item;
    }

    private List<Map<String, Object>> suggestedDeliverables(
            JsonNode previousSnapshot, Set<UUID> currentRequirementIds) {

        if (previousSnapshot == null
                || !previousSnapshot.has("suggestedDeliverables")
                || !previousSnapshot.get("suggestedDeliverables").isArray()) {
            return List.of();
        }

        List<Map<String, Object>> deliverables = new ArrayList<>();
        for (JsonNode deliverable :
                previousSnapshot.get("suggestedDeliverables")) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("tempId", deliverable.get("tempId"));
            item.put("title", deliverable.get("title"));
            item.put("description", deliverable.get("description"));

            List<String> basedOn = new ArrayList<>();
            JsonNode references = deliverable.get("basedOn");
            if (references != null && references.isArray()) {
                for (JsonNode reference : references) {
                    UUID requirementId;
                    if (!reference.isString()) {
                        throw new IllegalStateException(
                                "Stored deliverable has an invalid requirement reference");
                    }
                    try {
                        requirementId = UUID.fromString(reference.asString());
                    } catch (IllegalArgumentException exception) {
                        throw new IllegalStateException(
                                "Stored deliverable has an invalid requirement reference",
                                exception);
                    }
                    if (currentRequirementIds.contains(requirementId)) {
                        basedOn.add(requirementId.toString());
                    }
                }
            }
            item.put("basedOn", basedOn);
            deliverables.add(item);
        }
        return deliverables;
    }

    private String truncateCodePoints(String value, int maximum) {
        if (value == null) {
            return null;
        }
        int count = value.codePointCount(0, value.length());
        return count <= maximum
                ? value
                : value.substring(0, value.offsetByCodePoints(0, maximum));
    }
}
