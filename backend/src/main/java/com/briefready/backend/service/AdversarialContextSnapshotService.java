package com.briefready.backend.service;

import com.briefready.backend.entity.Project;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

@Service
public class AdversarialContextSnapshotService {
    private final ProjectRepository projects;
    private final RequirementRepository requirements;
    private final EvidenceRepository evidence;
    private final ClarificationRepository clarifications;
    private final DecisionRepository decisions;
    private final ScopeChangeRepository scopeChanges;
    private final BriefVersionRepository versions;
    private final RequirementRelationRepository relations;
    private final ObjectMapper mapper;

    public AdversarialContextSnapshotService(ProjectRepository projects,
            RequirementRepository requirements, EvidenceRepository evidence,
            ClarificationRepository clarifications, DecisionRepository decisions,
            ScopeChangeRepository scopeChanges, BriefVersionRepository versions,
            RequirementRelationRepository relations, ObjectMapper mapper) {
        this.projects = projects;
        this.requirements = requirements;
        this.evidence = evidence;
        this.clarifications = clarifications;
        this.decisions = decisions;
        this.scopeChanges = scopeChanges;
        this.versions = versions;
        this.relations = relations;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public CapturedSnapshot capture(UUID projectId) {
        Project project = projects.findByIdAndDeletedAtIsNull(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project " + projectId + " was not found"));
        var projectVersions = versions.findByProjectIdOrderByVersionNumberDesc(projectId);
        var latestVersion = projectVersions.isEmpty() ? null : projectVersions.getFirst();

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("schemaVersion", 1);
        snapshot.put("project", Map.of("id", project.getId().toString(), "name", project.getName(),
                "originalRequest", Objects.toString(project.getOriginalRequest(), "")));
        snapshot.put("projectOverview", latestVersion == null
                ? Objects.toString(project.getOriginalRequest(), "")
                : latestVersion.getSnapshot());
        snapshot.put("requirements", requirements.findByProjectId(projectId).stream()
                .sorted(Comparator.comparing(item -> item.getId().toString()))
                .map(item -> map("id", item.getId(), "title", item.getTitle(),
                        "description", item.getDescription(), "status", item.getStatus(),
                        "approvalStatus", item.getApprovalStatus(), "active", item.isActive(),
                        "approvedTitle", item.getApprovedTitle(),
                        "approvedDescription", item.getApprovedDescription(),
                        "sourceText", item.getSourceText()))
                .toList());
        snapshot.put("evidence", evidence.findByProjectId(projectId).stream()
                .sorted(Comparator.comparing(item -> item.getId().toString()))
                .map(item -> map("id", item.getId(), "requirementId",
                        item.getRequirement() == null ? null : item.getRequirement().getId(),
                        "scopeChangeId", item.getScopeChange() == null ? null : item.getScopeChange().getId(),
                        "lifecycleStatus", item.getLifecycleStatus(), "sourceText", item.getSourceText(),
                        "startOffset", item.getStartOffset(), "endOffset", item.getEndOffset()))
                .toList());
        snapshot.put("clarifications", clarifications.findByProjectId(projectId).stream()
                .sorted(Comparator.comparing(item -> item.getId().toString()))
                .map(item -> map("id", item.getId(), "requirementId",
                        item.getRequirement() == null ? null : item.getRequirement().getId(),
                        "question", item.getQuestion(), "answer", item.getAnswer(),
                        "status", item.getStatus(), "context", item.getContext()))
                .toList());
        snapshot.put("decisions", decisions.findByProjectId(projectId).stream()
                .sorted(Comparator.comparing(item -> item.getId().toString()))
                .map(item -> map("id", item.getId(), "clarificationId",
                        item.getClarification() == null ? null : item.getClarification().getId(),
                        "decisionText", item.getDecisionText(), "approvalStatus", item.getApprovalStatus()))
                .toList());
        snapshot.put("scopeChanges", scopeChanges.findByProjectIdOrderByCreatedAtDesc(projectId).stream()
                .sorted(Comparator.comparing(item -> item.getId().toString()))
                .map(item -> map("id", item.getId(), "changeType", item.getChangeType(),
                        "aiSuggestedType", item.getAiSuggestedType(), "aiConfidence", item.getAiConfidence(),
                        "title", item.getTitle(), "description", item.getDescription(),
                        "affectedRequirementIds", item.getAffectedRequirementIds(),
                        "originalText", item.getOriginalText(), "proposedText", item.getProposedText(),
                        "newClientRequest", item.getNewClientRequest(), "reason", item.getReason(),
                        "reviewStatus", item.getReviewStatus(), "removalReviewStatus", item.getRemovalReviewStatus(),
                        "requirementReviewStatus", item.getRequirementReviewStatus()))
                .toList());
        snapshot.put("briefVersion", latestVersion == null ? null : map(
                "id", latestVersion.getId(), "versionNumber", latestVersion.getVersionNumber(),
                "majorVersion", latestVersion.getMajorVersion(), "minorVersion", latestVersion.getMinorVersion(),
                "patchVersion", latestVersion.getPatchVersion(),
                "versionLabel", BriefVersioningService.versionLabel(latestVersion.getMajorVersion(),
                        latestVersion.getMinorVersion(), latestVersion.getPatchVersion()),
                "snapshot", latestVersion.getSnapshot(), "changeSummary", latestVersion.getChangeSummary()));
        snapshot.put("briefHistory", projectVersions.stream()
                .sorted(Comparator.comparing(item -> item.getVersionNumber()))
                .map(item -> map("id", item.getId(), "versionNumber", item.getVersionNumber(),
                        "majorVersion", item.getMajorVersion(), "minorVersion", item.getMinorVersion(),
                        "patchVersion", item.getPatchVersion(),
                        "versionLabel", BriefVersioningService.versionLabel(item.getMajorVersion(),
                                item.getMinorVersion(), item.getPatchVersion()),
                        "changeSummary", item.getChangeSummary()))
                .toList());
        snapshot.put("relationships", relations.findByProjectId(projectId).stream()
                .sorted(Comparator.comparing(item -> item.getId().toString()))
                .map(item -> map("id", item.getId(), "sourceNodeId", item.getSourceNodeId(),
                        "sourceNodeType", item.getSourceNodeType(), "targetNodeId", item.getTargetNodeId(),
                        "targetNodeType", item.getTargetNodeType(), "relationType", item.getRelationType(),
                        "reason", item.getReason()))
                .toList());

        try {
            String content = mapper.writeValueAsString(snapshot);
            return new CapturedSnapshot(content, sha256(content), latestVersion);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not serialize adversarial context snapshot", exception);
        }
    }

    private Map<String, Object> map(Object... pairs) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) result.put((String) pairs[index], pairs[index + 1]);
        return result;
    }

    private String sha256(String content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }

    public record CapturedSnapshot(String content, String contentHash,
                                   com.briefready.backend.entity.BriefVersion briefVersion) {}
}
