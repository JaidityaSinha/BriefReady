package com.briefready.backend.service;

import com.briefready.backend.dto.response.*;
import com.briefready.backend.entity.*;
import com.briefready.backend.enums.EvidenceLifecycleStatus;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class ProjectReadService {

    private final ProjectRepository projectRepository;
    private final RequirementRepository requirementRepository;
    private final EvidenceRepository evidenceRepository;
    private final ClarificationRepository clarificationRepository;
    private final DecisionRepository decisionRepository;
    private final RequirementRelationRepository relationRepository;
    private final BriefVersionRepository briefVersionRepository;
    private final ScopeChangeRepository scopeChangeRepository;
    private final ObjectMapper objectMapper;

    public ProjectReadService(
            ProjectRepository projectRepository,
            RequirementRepository requirementRepository,
            EvidenceRepository evidenceRepository,
            ClarificationRepository clarificationRepository,
            DecisionRepository decisionRepository,
            RequirementRelationRepository relationRepository,
            BriefVersionRepository briefVersionRepository,
            ScopeChangeRepository scopeChangeRepository,
            ObjectMapper objectMapper) {

        this.projectRepository = projectRepository;
        this.requirementRepository = requirementRepository;
        this.evidenceRepository = evidenceRepository;
        this.clarificationRepository = clarificationRepository;
        this.decisionRepository = decisionRepository;
        this.relationRepository = relationRepository;
        this.briefVersionRepository = briefVersionRepository;
        this.scopeChangeRepository = scopeChangeRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<ProjectResponseDTO> getProjects() {
        return projectRepository.findByDeletedAtIsNullOrderByUpdatedAtDesc().stream()
                .map(project -> ProjectResponseDTO.builder()
                        .id(project.getId())
                        .name(project.getName())
                        .originalRequest(project.getOriginalRequest())
                        .createdAt(project.getCreatedAt())
                        .updatedAt(project.getUpdatedAt())
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public ProjectResponseDTO getProject(UUID projectId) {
        Project project = requireProject(projectId);

        return ProjectResponseDTO.builder()
                .id(project.getId())
                .name(project.getName())
                .originalRequest(project.getOriginalRequest())
                .createdAt(project.getCreatedAt())
                .updatedAt(project.getUpdatedAt())
                .build();
    }

    @Transactional(readOnly = true)
    public List<RequirementResponseDTO> getRequirements(UUID projectId) {
        requireProjectExists(projectId);

        return requirementRepository.findByProjectId(projectId).stream()
                .map(requirement -> RequirementResponseDTO.builder()
                        .id(requirement.getId())
                        .projectId(projectId)
                        .title(requirement.getTitle())
                        .description(requirement.getDescription())
                        .status(requirement.getStatus())
                        .approvalStatus(requirement.getApprovalStatus())
                        .sourceText(requirement.getSourceText())
                        .approvedTitle(requirement.getApprovedTitle())
                        .approvedDescription(requirement.getApprovedDescription())
                        .active(requirement.isActive())
                        .createdAt(requirement.getCreatedAt())
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EvidenceResponseDTO> getEvidence(UUID projectId) {
        requireProjectExists(projectId);

        return evidenceRepository.findByProjectId(projectId).stream()
                .map(evidence -> EvidenceResponseDTO.builder()
                        .id(evidence.getId())
                        .projectId(projectId)
                        .requirementId(evidence.getRequirement() == null
                                ? null : evidence.getRequirement().getId())
                        .scopeChangeId(evidence.getScopeChange() == null
                                ? null : evidence.getScopeChange().getId())
                        .lifecycleStatus(evidence.getLifecycleStatus())
                        .sourceText(evidence.getSourceText())
                        .startOffset(evidence.getStartOffset())
                        .endOffset(evidence.getEndOffset())
                        .createdAt(evidence.getCreatedAt())
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ClarificationResponseDTO> getClarifications(UUID projectId) {
        requireProjectExists(projectId);

        return clarificationRepository.findByProjectId(projectId).stream()
                .map(clarification -> ClarificationResponseDTO.builder()
                        .id(clarification.getId())
                        .projectId(projectId)
                        .requirementId(clarification.getRequirement() == null
                                ? null : clarification.getRequirement().getId())
                        .question(clarification.getQuestion())
                        .answer(clarification.getAnswer())
                        .status(clarification.getStatus())
                        .context(clarification.getContext())
                        .createdAt(clarification.getCreatedAt())
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public ProjectGraphResponseDTO getGraph(UUID projectId) {
        Project project = requireProject(projectId);

        List<GraphNodeResponseDTO> nodes = new ArrayList<>();
        Map<UUID, String> nodeTypes = new HashMap<>();

        addNode(nodes, nodeTypes, project.getId(), "SOURCE",
                "Original request", data(
                        "originalRequest", project.getOriginalRequest(),
                        "createdAt", project.getCreatedAt()));

        requirementRepository.findByProjectId(projectId).forEach(requirement ->
                addNode(nodes, nodeTypes, requirement.getId(), "REQUIREMENT",
                        requirement.getTitle(), data(
                                "description", requirement.getDescription(),
                                "status", requirement.getStatus(),
                                "approvalStatus", requirement.getApprovalStatus(),
                                "sourceText", requirement.getSourceText(),
                                "createdAt", requirement.getCreatedAt())));

        List<Evidence> projectEvidence =
                evidenceRepository.findByProjectId(projectId);

        projectEvidence.forEach(evidence ->
                addNode(nodes, nodeTypes, evidence.getId(), "EVIDENCE",
                        "Evidence", data(
                                "sourceText", evidence.getSourceText(),
                                "startOffset", evidence.getStartOffset(),
                                "endOffset", evidence.getEndOffset(),
                                "lifecycleStatus", evidence.getLifecycleStatus(),
                                "scopeChangeId", evidence.getScopeChange() == null
                                        ? null : evidence.getScopeChange().getId(),
                                "requirementId",
                                evidence.getLifecycleStatus()
                                        != EvidenceLifecycleStatus.ACTIVE
                                        || evidence.getRequirement() == null
                                        ? null : evidence.getRequirement().getId())));

        scopeChangeRepository.findByProjectIdOrderByCreatedAtDesc(projectId)
                .forEach(change -> addNode(nodes, nodeTypes, change.getId(),
                        "SCOPE_CHANGE", change.getTitle(), data(
                                "changeType", change.getChangeType(),
                                "description", change.getDescription(),
                                "reviewStatus", change.getReviewStatus(),
                                "removalReviewStatus", change.getRemovalReviewStatus(),
                                "requirementReviewStatus",
                                change.getRequirementReviewStatus(),
                                "newClientRequest", change.getNewClientRequest(),
                                "createdAt", change.getCreatedAt())));

        clarificationRepository.findByProjectId(projectId)
                .forEach(clarification ->
                        addNode(nodes, nodeTypes, clarification.getId(),
                                "CLARIFICATION", clarification.getQuestion(), data(
                                        "question", clarification.getQuestion(),
                                        "context", clarification.getContext(),
                                        "answer", clarification.getAnswer(),
                                        "status", clarification.getStatus(),
                                        "requirementId",
                                        clarification.getRequirement() == null
                                                ? null
                                                : clarification.getRequirement().getId())));

        decisionRepository.findByProjectId(projectId)
                .forEach(decision ->
                        addNode(nodes, nodeTypes, decision.getId(), "DECISION",
                                decision.getDecisionText(), data(
                                        "decisionText", decision.getDecisionText(),
                                        "approvalStatus", decision.getApprovalStatus(),
                                        "clarificationId",
                                        decision.getClarification() == null
                                                ? null
                                                : decision.getClarification().getId(),
                                        "createdAt", decision.getCreatedAt())));

        List<RequirementRelation> persistedRelations =
                relationRepository.findByProjectId(projectId);

        List<GraphEdgeResponseDTO> edges =
                new ArrayList<>(persistedRelations.stream()
                        .map(relation -> toGraphEdge(relation, nodeTypes))
                        .toList());

        Set<UUID> evidenceLinkedToSource = new HashSet<>();

        persistedRelations.stream()
                .filter(relation ->
                        relation.getSourceNodeType().equals("EVIDENCE")
                                && relation.getTargetNodeType().equals("SOURCE")
                                && relation.getTargetNodeId().equals(projectId))
                .map(RequirementRelation::getSourceNodeId)
                .forEach(evidenceLinkedToSource::add);

        projectEvidence.stream()
                .filter(item ->
                        !evidenceLinkedToSource.contains(item.getId()))
                .map(item -> GraphEdgeResponseDTO.builder()
                        .id(UUID.nameUUIDFromBytes(
                                ("evidence-source:" + item.getId())
                                        .getBytes(StandardCharsets.UTF_8)))
                        .source(item.getId().toString())
                        .target(projectId.toString())
                        .relationType("EXTRACTED_FROM")
                        .reason(
                                "Evidence is attached to this project's original request."
                        )
                        .build())
                .forEach(edges::add);

        return ProjectGraphResponseDTO.builder()
                .projectId(projectId)
                .nodes(nodes)
                .edges(edges)
                .build();
    }

    @Transactional(readOnly = true)
    public List<BriefVersionSummaryDTO> getBriefVersions(UUID projectId) {
        requireProjectExists(projectId);

        return briefVersionRepository
                .findByProjectIdOrderByVersionNumberDesc(projectId)
                .stream()
                .map(version -> BriefVersionSummaryDTO.builder()
                        .id(version.getId())
                        .versionNumber(version.getVersionNumber())
                        .majorVersion(version.getMajorVersion())
                        .minorVersion(version.getMinorVersion())
                        .patchVersion(version.getPatchVersion())
                        .versionLabel(BriefVersioningService.versionLabel(
                                version.getMajorVersion(),
                                version.getMinorVersion(),
                                version.getPatchVersion()))
                        .changeSummary(version.getChangeSummary())
                        .createdAt(version.getCreatedAt())
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public BriefVersionResponseDTO getBriefVersion(
            UUID projectId, Integer versionNumber) {

        requireProjectExists(projectId);

        BriefVersion version = briefVersionRepository
                .findByProjectIdAndVersionNumber(projectId, versionNumber)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Brief version " + versionNumber
                                + " was not found for project " + projectId));

        try {
            ObjectNode snapshot = (ObjectNode) objectMapper.readTree(version.getSnapshot());
            snapshot.put("versionNumber", version.getVersionNumber());
            snapshot.put("majorVersion", version.getMajorVersion());
            snapshot.put("minorVersion", version.getMinorVersion());
            snapshot.put("patchVersion", version.getPatchVersion());
            snapshot.put("versionLabel", BriefVersioningService.versionLabel(
                    version.getMajorVersion(), version.getMinorVersion(), version.getPatchVersion()));
            return BriefVersionResponseDTO.builder()
                    .id(version.getId())
                    .projectId(projectId)
                    .versionNumber(version.getVersionNumber())
                    .majorVersion(version.getMajorVersion())
                    .minorVersion(version.getMinorVersion())
                    .patchVersion(version.getPatchVersion())
                    .versionLabel(BriefVersioningService.versionLabel(
                            version.getMajorVersion(),
                            version.getMinorVersion(),
                            version.getPatchVersion()))
                    .snapshot(snapshot)
                    .changeSummary(version.getChangeSummary())
                    .createdAt(version.getCreatedAt())
                    .build();

        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "Stored brief version contains invalid JSON", exception);
        }
    }

    private Project requireProject(UUID projectId) {
        return projectRepository.findByIdAndDeletedAtIsNull(projectId)
                .orElseThrow(() -> projectNotFound(projectId));
    }

    private void requireProjectExists(UUID projectId) {
        if (projectRepository.findByIdAndDeletedAtIsNull(projectId).isEmpty()) {
            throw projectNotFound(projectId);
        }
    }

    private ResourceNotFoundException projectNotFound(UUID projectId) {
        return new ResourceNotFoundException(
                "Project " + projectId + " was not found");
    }

    private void addNode(
            List<GraphNodeResponseDTO> nodes,
            Map<UUID, String> nodeTypes,
            UUID id,
            String type,
            String label,
            Map<String, Object> nodeData) {

        String previousType = nodeTypes.putIfAbsent(id, type);

        if (previousType != null) {
            throw new IllegalStateException(
                    "Multiple graph nodes share the same ID: " + id);
        }

        nodes.add(GraphNodeResponseDTO.builder()
                .id(id.toString())
                .type(type)
                .label(label)
                .data(nodeData)
                .build());
    }

    private GraphEdgeResponseDTO toGraphEdge(
            RequirementRelation relation,
            Map<UUID, String> nodeTypes) {

        String sourceType = nodeTypes.get(relation.getSourceNodeId());
        String targetType = nodeTypes.get(relation.getTargetNodeId());

        if (!relation.getSourceNodeType().equals(sourceType)
                || !relation.getTargetNodeType().equals(targetType)) {

            throw new IllegalStateException(
                    "Stored graph relationship references an invalid node");
        }

        return GraphEdgeResponseDTO.builder()
                .id(relation.getId())
                .source(relation.getSourceNodeId().toString())
                .target(relation.getTargetNodeId().toString())
                .relationType(relation.getRelationType().name())
                .reason(relation.getReason())
                .build();
    }

    private Map<String, Object> data(Object... entries) {
        Map<String, Object> values = new LinkedHashMap<>();

        for (int i = 0; i < entries.length; i += 2) {
            values.put((String) entries[i], entries[i + 1]);
        }

        return values;
    }
}
