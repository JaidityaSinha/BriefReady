package com.briefready.backend.service;

import com.briefready.backend.dto.response.AdversarialGraphResponseDTO;
import com.briefready.backend.entity.AdversarialFinding;
import com.briefready.backend.entity.AdversarialFindingReviewEvent;
import com.briefready.backend.entity.AdversarialRun;
import com.briefready.backend.entity.BriefVersion;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.AdversarialAnalystExecutionRepository;
import com.briefready.backend.repository.AdversarialFindingRepository;
import com.briefready.backend.repository.AdversarialFindingRelationshipRepository;
import com.briefready.backend.repository.AdversarialFindingReviewEventRepository;
import com.briefready.backend.repository.AdversarialRunRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class AdversarialGraphService {
    private final AdversarialRunRepository runs;
    private final AdversarialFindingRepository findings;
    private final AdversarialFindingRelationshipRepository relationships;
    private final AdversarialAnalystExecutionRepository analystExecutions;
    private final AdversarialFindingReviewEventRepository reviewEvents;
    private final ObjectMapper mapper;

    public AdversarialGraphService(AdversarialRunRepository runs, AdversarialFindingRepository findings,
            AdversarialFindingRelationshipRepository relationships,
            AdversarialAnalystExecutionRepository analystExecutions,
            AdversarialFindingReviewEventRepository reviewEvents, ObjectMapper mapper) {
        this.runs = runs;
        this.findings = findings;
        this.relationships = relationships;
        this.analystExecutions = analystExecutions;
        this.reviewEvents = reviewEvents;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public AdversarialGraphResponseDTO get(UUID projectId, UUID runId) {
        AdversarialRun run = runs.findByIdAndProjectId(runId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Adversarial run was not found"));
        Map<String, AdversarialGraphResponseDTO.Node> nodes = new LinkedHashMap<>();
        List<AdversarialGraphResponseDTO.Edge> edges = new ArrayList<>();
        Set<String> edgeIds = new LinkedHashSet<>();
        Map<String, Map<String, Object>> requirements = new LinkedHashMap<>();

        try {
            Map<String, Object> snapshot = mapper.readValue(run.getContextSnapshot(), Map.class);
            Object raw = snapshot.get("requirements");
            if (raw instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> requirement && requirement.get("id") != null) {
                        requirements.put(requirement.get("id").toString(), (Map<String, Object>) requirement);
                    }
                }
            }
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored context snapshot is invalid", exception);
        }

        addNode(nodes, "run:" + runId, "RUN", "Adversarial run", data(
                "status", run.getStatus() == null ? null : run.getStatus().name(),
                "createdAt", run.getCreatedAt(), "completedAt", run.getCompletedAt(),
                "contentHash", run.getContentHash()));

        List<AdversarialFinding> runFindings = findings.findByRunIdOrderByCreatedAtAsc(runId);
        Map<String, Long> analystFindingCounts = new LinkedHashMap<>();
        for (AdversarialFinding finding : runFindings) {
            List<String> analystsForFinding = readList(finding.getAnalysts());
            if (analystsForFinding.isEmpty()) analystsForFinding = List.of(finding.getAnalyst());
            for (String analyst : analystsForFinding) {
                analystFindingCounts.merge(analyst, 1L, Long::sum);
            }
        }

        analystExecutions.findByRunIdOrderByAnalystAsc(runId).forEach(execution -> {
            String analystId = "analyst:" + execution.getAnalyst();
            addNode(nodes, analystId, "ANALYST", execution.getAnalyst(), data(
                    "analyst", execution.getAnalyst(), "status", execution.getStatus().name(),
                    "findingCount", analystFindingCounts.getOrDefault(execution.getAnalyst(), 0L),
                    "attempts", execution.getAttempts(), "completedAt", execution.getCompletedAt(),
                    "failureMessage", execution.getFailureMessage(), "retryHistory", execution.getRetryHistory()));
            addEdge(nodes, edges, edgeIds, "run-analyst:" + execution.getId(), "run:" + runId,
                    analystId, "EXECUTED", null);
        });

        if (run.getBriefVersion() != null) {
            BriefVersion contextVersion = run.getBriefVersion();
            String versionId = addVersionNode(nodes, contextVersion, "BRIEF_VERSION", "RUN_CONTEXT");
            addEdge(nodes, edges, edgeIds, "run-version:" + contextVersion.getId(), "run:" + runId,
                    versionId, "BASED_ON", null);
        }

        for (AdversarialFinding finding : runFindings) {
            String findingId = "finding:" + finding.getId();
            List<String> analystsForFinding = readList(finding.getAnalysts());
            if (analystsForFinding.isEmpty()) analystsForFinding = List.of(finding.getAnalyst());
            Map<String, Object> findingData = data(
                    "severity", finding.getSeverity(), "likelihood", finding.getLikelihood(),
                    "confidence", finding.getConfidence(), "priority", finding.getPriority(),
                    "reviewStatus", finding.getReviewStatus().name(), "reasoning", finding.getFailureScenario(),
                    "analysts", analystsForFinding, "riskBasis", finding.getRiskBasis(),
                    "resolution", finding.getResolution(), "originalOutputs", readList(finding.getOriginalOutput()),
                    "resolutionActorUserId", finding.getResolutionActor() == null ? null : finding.getResolutionActor().getId(),
                    "resolutionActorEmail", finding.getResolutionActor() == null ? null : finding.getResolutionActor().getEmail(),
                    "resolutionAt", finding.getResolutionAt(), "resolutionBriefVersionId",
                    finding.getResolutionBriefVersion() == null ? null : finding.getResolutionBriefVersion().getId(),
                    "mergedIntoFindingId", finding.getMergedIntoFindingId(), "createdAt", finding.getCreatedAt());
            addNode(nodes, findingId, "FINDING", finding.getTitle(), findingData);
            addEdge(nodes, edges, edgeIds, "run-finding:" + finding.getId(), "run:" + runId,
                    findingId, "PRODUCED", null);

            for (String analyst : analystsForFinding) {
                String analystId = "analyst:" + analyst;
                if (!nodes.containsKey(analystId)) {
                    addNode(nodes, analystId, "ANALYST", analyst, data(
                            "analyst", analyst, "status", null,
                            "findingCount", analystFindingCounts.getOrDefault(analyst, 0L)));
                    addEdge(nodes, edges, edgeIds, "run-analyst:" + analyst, "run:" + runId,
                            analystId, "EXECUTED", null);
                }
                addEdge(nodes, edges, edgeIds, "finding-analyst:" + finding.getId() + ":" + analyst,
                        analystId, findingId, "IDENTIFIED_BY", null);
            }

            for (String requirementId : readList(finding.getAffectedRequirementIds())) {
                Map<String, Object> requirement = requirements.get(requirementId);
                if (requirement == null) continue;
                String nodeId = "requirement:" + requirementId;
                addNode(nodes, nodeId, "REQUIREMENT",
                        Objects.toString(requirement.getOrDefault("title", "Requirement")),
                        data("requirementId", requirementId,
                                "description", Objects.toString(requirement.get("description"), "")));
                addEdge(nodes, edges, edgeIds, "affects:" + requirementId + ":" + finding.getId(),
                        nodeId, findingId, "AFFECTS", null);
            }

            List<String> evidence = readList(finding.getEvidence());
            for (int index = 0; index < evidence.size(); index++) {
                String evidenceId = "evidence:" + finding.getId() + ":" + index;
                addNode(nodes, evidenceId, "EVIDENCE", evidence.get(index),
                        data("origin", "SOURCE_EVIDENCE", "excerpt", evidence.get(index)));
                addEdge(nodes, edges, edgeIds, "supported:" + finding.getId() + ":" + index,
                        findingId, evidenceId, "SUPPORTED_BY", null);
            }

            if (finding.getSuggestedMitigation() != null && !finding.getSuggestedMitigation().isBlank()) {
                String mitigationId = "mitigation:" + finding.getId();
                addNode(nodes, mitigationId, "MITIGATION", finding.getSuggestedMitigation(),
                        data("origin", "SUGGESTED_MITIGATION", "humanApproved", false));
                addEdge(nodes, edges, edgeIds, "mitigated:" + finding.getId(),
                        findingId, mitigationId, "MITIGATED_BY", null);
            }

            if (finding.getMergedIntoFindingId() != null) {
                addEdge(nodes, edges, edgeIds, "merged:" + finding.getId(), findingId,
                        "finding:" + finding.getMergedIntoFindingId(), "MERGED_INTO", null);
            }
        }

        Map<String, String> latestDecisionByFinding = new HashMap<>();
        for (AdversarialFindingReviewEvent event : reviewEvents.findByRunIdWithDetailsOrderByCreatedAtAsc(runId)) {
            String findingId = "finding:" + event.getFinding().getId();
            if (!nodes.containsKey(findingId)) continue;
            String actorId = "reviewer:" + event.getActor().getId();
            addNode(nodes, actorId, "REVIEWER", event.getActor().getDisplayName(), data(
                    "userId", event.getActor().getId(), "displayName", event.getActor().getDisplayName(),
                    "email", event.getActor().getEmail()));
            if ("RESPONSE".equals(event.getEventType())) {
                String responseId = "response:" + event.getId();
                addNode(nodes, responseId, "HUMAN_RESPONSE", "Human response", data(
                        "eventId", event.getId(), "text", event.getResolution(), "status", event.getStatus(),
                        "authorUserId", event.getActor().getId(), "authorName", event.getActor().getDisplayName(),
                        "authorEmail", event.getActor().getEmail(), "authoredAt", event.getCreatedAt(),
                        "humanAuthored", true, "findingId", event.getFinding().getId(),
                        "decisionId", latestDecisionByFinding.get(findingId)));
                addEdge(nodes, edges, edgeIds, "response-finding:" + event.getId(), responseId,
                        findingId, "RESPONDED_TO", null);
                String latestDecision = latestDecisionByFinding.get(findingId);
                if (latestDecision != null) {
                    addEdge(nodes, edges, edgeIds, "decision-response:" + event.getId(), latestDecision,
                            responseId, "HAS_RESPONSE", null);
                }
                addEdge(nodes, edges, edgeIds, "response-reviewer:" + event.getId(), responseId,
                        actorId, "AUTHORED_BY", null);
                continue;
            }
            String decisionId = "decision:" + event.getId();
            addNode(nodes, decisionId, "DECISION", event.getStatus() + " decision", data(
                    "eventId", event.getId(), "status", event.getStatus(), "explanation", event.getResolution(),
                    "reviewerUserId", event.getActor().getId(), "reviewerName", event.getActor().getDisplayName(),
                    "reviewerEmail", event.getActor().getEmail(), "reviewedAt", event.getCreatedAt(),
                    "findingId", event.getFinding().getId(),
                    "briefVersionId", event.getBriefVersion() == null ? null : event.getBriefVersion().getId()));
            addEdge(nodes, edges, edgeIds, "finding-decision:" + event.getId(), findingId,
                    decisionId, "HAS_DECISION", null);
            addEdge(nodes, edges, edgeIds, "decision-reviewer:" + event.getId(), decisionId,
                    actorId, "REVIEWED_BY", null);
            latestDecisionByFinding.put(findingId, decisionId);

            if (event.getResolution() != null && !event.getResolution().isBlank()) {
                String responseId = "response:" + event.getId();
                addNode(nodes, responseId, "HUMAN_RESPONSE", "Human response", data(
                        "eventId", event.getId(), "text", event.getResolution(), "status", event.getStatus(),
                        "authorUserId", event.getActor().getId(), "authorName", event.getActor().getDisplayName(),
                        "authorEmail", event.getActor().getEmail(), "authoredAt", event.getCreatedAt(),
                        "humanAuthored", true, "findingId", event.getFinding().getId(), "decisionId", event.getId()));
                addEdge(nodes, edges, edgeIds, "response-finding:" + event.getId(), responseId,
                        findingId, "RESPONDED_TO", null);
                addEdge(nodes, edges, edgeIds, "decision-response:" + event.getId(), decisionId,
                        responseId, "HAS_RESPONSE", null);
            }

            if ("ADDRESSED".equals(event.getStatus()) && event.getBriefVersion() != null) {
                BriefVersion version = event.getBriefVersion();
                String versionId = addVersionNode(nodes, version, "BRIEF_PATCH", "ADVERSARIAL_RESOLUTION");
                addEdge(nodes, edges, edgeIds, "decision-patch:" + event.getId(), decisionId,
                        versionId, "PRODUCED", event.getResolution());
            }
        }

        relationships.findBySourceFindingRunIdOrTargetFindingRunId(runId, runId).stream()
                .filter(item -> "RELATED".equals(item.getRelationshipType()))
                .forEach(item -> addEdge(nodes, edges, edgeIds, "related:" + item.getId(),
                        "finding:" + item.getSourceFinding().getId(),
                        "finding:" + item.getTargetFinding().getId(), "RELATED_TO", item.getReason()));

        return new AdversarialGraphResponseDTO(projectId.toString(), runId.toString(),
                List.copyOf(nodes.values()), List.copyOf(edges));
    }

    @SuppressWarnings("unchecked")
    private String addVersionNode(Map<String, AdversarialGraphResponseDTO.Node> nodes,
            BriefVersion version, String type, String role) {
        String id = "brief-version:" + version.getId();
        Map<String, Object> details = data("briefVersionId", version.getId(),
                "versionNumber", version.getVersionNumber(),
                "versionLabel", version.getMajorVersion() + "." + version.getMinorVersion(),
                "changeSummary", version.getChangeSummary(), "createdAt", version.getCreatedAt(), "role", role);
        if ("BRIEF_PATCH".equals(type)) {
            try {
                Map<String, Object> snapshot = mapper.readValue(version.getSnapshot(), Map.class);
                details.put("patchDetails", snapshot.get("adversarialPatch"));
            } catch (JacksonException exception) {
                throw new IllegalStateException("Stored brief version is invalid", exception);
            }
        }
        addNode(nodes, id, type, "Brief v" + version.getMajorVersion() + "." + version.getMinorVersion(), details);
        return id;
    }

    private void addNode(Map<String, AdversarialGraphResponseDTO.Node> nodes,
            String id, String type, String label, Map<String, Object> data) {
        nodes.putIfAbsent(id, new AdversarialGraphResponseDTO.Node(id, type, label, data));
    }

    private void addEdge(Map<String, AdversarialGraphResponseDTO.Node> nodes,
            List<AdversarialGraphResponseDTO.Edge> edges, Set<String> edgeIds,
            String id, String source, String target, String type, String reason) {
        if (nodes.containsKey(source) && nodes.containsKey(target) && edgeIds.add(id)) {
            edges.add(new AdversarialGraphResponseDTO.Edge(id, source, target, type, reason));
        }
    }

    private Map<String, Object> data(Object... pairs) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) result.put((String) pairs[index], pairs[index + 1]);
        return result;
    }

    private List<String> readList(String value) {
        try {
            var root = mapper.readTree(value);
            List<String> result = new ArrayList<>();
            if (root != null && root.isArray()) {
                root.forEach(item -> result.add(item.isTextual() ? item.asString() : item.toString()));
            }
            return result;
        } catch (JacksonException exception) {
            return List.of();
        }
    }
}
