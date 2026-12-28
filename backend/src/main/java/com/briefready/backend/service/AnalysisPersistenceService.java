package com.briefready.backend.service;

import com.briefready.backend.dto.response.*;
import com.briefready.backend.entity.Clarification;
import com.briefready.backend.entity.Evidence;
import com.briefready.backend.entity.Project;
import com.briefready.backend.entity.Requirement;
import com.briefready.backend.entity.RequirementRelation;
import com.briefready.backend.enums.ApprovalStatus;
import com.briefready.backend.enums.ClarificationStatus;
import com.briefready.backend.enums.RelationType;
import com.briefready.backend.enums.RequirementStatus;
import com.briefready.backend.repository.BriefVersionRepository;
import com.briefready.backend.repository.ClarificationRepository;
import com.briefready.backend.repository.EvidenceRepository;
import com.briefready.backend.repository.ProjectRepository;
import com.briefready.backend.repository.RequirementRepository;
import com.briefready.backend.repository.RequirementRelationRepository;
import com.briefready.backend.entity.BriefVersion;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.util.*;
import java.util.stream.Collectors;

import static com.briefready.backend.service.BriefVersioningService.versionLabel;

@Service
public class AnalysisPersistenceService {

    private final ProjectRepository projectRepository;
    private final RequirementRepository requirementRepository;
    private final EvidenceRepository evidenceRepository;
    private final ClarificationRepository clarificationRepository;
    private final RequirementRelationRepository requirementRelationRepository;
    private final BriefVersionRepository briefVersionRepository;
    private final ObjectMapper objectMapper;
    private final ProjectMembershipService membershipService;

    public AnalysisPersistenceService(ProjectRepository projectRepository,
                                      RequirementRepository requirementRepository,
                                      EvidenceRepository evidenceRepository,
                                      ClarificationRepository clarificationRepository,
                                      RequirementRelationRepository requirementRelationRepository,
                                      BriefVersionRepository briefVersionRepository,
                                      ObjectMapper objectMapper,
                                      ProjectMembershipService membershipService) {
        this.projectRepository = projectRepository;
        this.requirementRepository = requirementRepository;
        this.evidenceRepository = evidenceRepository;
        this.clarificationRepository = clarificationRepository;
        this.requirementRelationRepository = requirementRelationRepository;
        this.briefVersionRepository = briefVersionRepository;
        this.objectMapper = objectMapper;
        this.membershipService = membershipService;
    }

    @Transactional
    public Project createProject(
            String originalRequest,
            AnalysisResponseDTO analysisResponse) {

        String projectName = analysisResponse.getProjectTitle();

        if (projectName == null || projectName.isBlank()) {
            projectName = analysisResponse.getProjectOverview();
        }
        if (projectName == null || projectName.isBlank()) {
            projectName = originalRequest;
        }
        projectName = truncateWords(projectName, 10);
        projectName = truncateCodePoints(projectName, 200);

        Project project = Project.builder()
                .name(projectName)
                .originalRequest(originalRequest)
                .build();

        return projectRepository.save(project);
    }


    public Map<String, Requirement> saveRequirements(
            Project project,
            AnalysisResponseDTO analysisResponse) {

        Map<String, Requirement> savedRequirements = new HashMap<>();

        for (RequirementAnalysisDTO dto : analysisResponse.getRequirements()) {

            RequirementStatus status = switch (dto.getClassification()) {
                case "EXPLICIT" -> RequirementStatus.CONFIRMED;
                case "INFERRED" -> RequirementStatus.INFERRED;
                case "UNCLEAR" -> RequirementStatus.UNCLEAR;
                default -> throw new IllegalStateException(
                        "Unsupported classification: " + dto.getClassification()
                );
            };

            String sourceText = null;

            if (dto.getEvidence() != null && !dto.getEvidence().isEmpty()) {
                sourceText = dto.getEvidence().stream()
                        .map(EvidenceDTO::getText)
                        .collect(Collectors.joining("\n"));
            }

            Requirement requirement = Requirement.builder()
                    .project(project)
                    .title(dto.getTitle())
                    .description(dto.getDescription())
                    .status(status)
                    .approvalStatus(ApprovalStatus.PENDING)
                    .sourceText(sourceText)
                    .build();

            Requirement saved = requirementRepository.save(requirement);

            savedRequirements.put(dto.getTempId(), saved);
        }

        return savedRequirements;
    }


    @Transactional
    public Project persistAnalysis(
            String originalRequest,
            AnalysisResponseDTO analysisResponse,
            UUID ownerUserId) {

        Project project = createProject(originalRequest, analysisResponse);
        membershipService.createOwnerMembership(project, ownerUserId);

        Map<String, Requirement> savedRequirements =
                saveRequirements(project, analysisResponse);

        Map<String, Evidence> savedEvidence =
                saveEvidence(project, analysisResponse, savedRequirements);

        Map<String, Clarification> savedClarifications =
                saveClarifications(project, analysisResponse);

        List<RequirementRelation> savedRelationships = saveRelationships(
                project, analysisResponse, savedRequirements, savedEvidence,
                savedClarifications);
        savedRelationships.addAll(saveEvidenceSourceRelationships(
                project, savedEvidence));

        saveInitialBriefVersion(project, analysisResponse, savedRequirements,
                savedEvidence, savedClarifications, savedRelationships);

        return project;
    }



    public Map<String, Evidence> saveEvidence(
            Project project,
            AnalysisResponseDTO analysisResponse,
            Map<String, Requirement> savedRequirements) {

        Map<String, Evidence> savedEvidence = new HashMap<>();

        for (RequirementAnalysisDTO requirementDTO :
                analysisResponse.getRequirements()) {

            Requirement savedRequirement =
                    savedRequirements.get(requirementDTO.getTempId());

            if (requirementDTO.getEvidence() == null) {
                continue;
            }

            for (EvidenceDTO evidenceDTO : requirementDTO.getEvidence()) {

                Evidence evidence = Evidence.builder()
                        .project(project)
                        .requirement(savedRequirement)
                        .sourceText(evidenceDTO.getText())
                        .startOffset(evidenceDTO.getStartOffset())
                        .endOffset(evidenceDTO.getEndOffset())
                        .build();

                Evidence saved = evidenceRepository.save(evidence);
                savedEvidence.put(evidenceDTO.getTempId(), saved);
            }
        }

        return savedEvidence;
    }


    public Map<String, Clarification> saveClarifications(
            Project project,
            AnalysisResponseDTO analysisResponse) {

        Map<String, Clarification> savedClarifications = new HashMap<>();

        // Save ambiguities
        if (analysisResponse.getAmbiguities() != null) {

            for (AmbiguityDTO dto : analysisResponse.getAmbiguities()) {

                String context = "Phrase: " + dto.getPhrase()
                        + "\nIssue: " + dto.getIssue();

                Clarification clarification = Clarification.builder()
                        .project(project)
                        .question(dto.getQuestion())
                        .context(context)
                        .status(ClarificationStatus.OPEN)
                        .build();

                Clarification saved =
                        clarificationRepository.save(clarification);

                savedClarifications.put(dto.getTempId(), saved);
            }
        }

        // Save missing decisions
        if (analysisResponse.getMissingDecisions() != null) {

            for (MissingDecisionDTO dto :
                    analysisResponse.getMissingDecisions()) {

                String context = "Missing decision: " + dto.getTopic();

                Clarification clarification = Clarification.builder()
                        .project(project)
                        .question(dto.getQuestion())
                        .context(context)
                        .status(ClarificationStatus.OPEN)
                        .build();

                Clarification saved =
                        clarificationRepository.save(clarification);

                savedClarifications.put(dto.getTempId(), saved);
            }
        }

        return savedClarifications;
    }

    private List<RequirementRelation> saveRelationships(
            Project project,
            AnalysisResponseDTO analysisResponse,
            Map<String, Requirement> savedRequirements,
            Map<String, Evidence> savedEvidence,
            Map<String, Clarification> savedClarifications) {

        Map<String, GraphNode> nodes = new HashMap<>();
        savedRequirements.forEach((tempId, requirement) ->
                nodes.put(tempId, new GraphNode(requirement.getId(), "REQUIREMENT")));
        savedEvidence.forEach((tempId, evidence) ->
                nodes.put(tempId, new GraphNode(evidence.getId(), "EVIDENCE")));
        savedClarifications.forEach((tempId, clarification) ->
                nodes.put(tempId, new GraphNode(clarification.getId(), "CLARIFICATION")));

        List<RequirementRelation> savedRelationships = new ArrayList<>();
        if (analysisResponse.getSuggestedRelationships() == null) {
            return savedRelationships;
        }

        for (SuggestedRelationshipDTO dto :
                analysisResponse.getSuggestedRelationships()) {
            GraphNode source = nodes.get(dto.getSourceTempId());
            GraphNode target = nodes.get(dto.getTargetTempId());
            if (source == null || target == null) {
                throw new IllegalStateException(
                        "Relationship references a node that cannot be persisted"
                );
            }

            RequirementRelation relation = RequirementRelation.builder()
                    .project(project)
                    .sourceNodeId(source.id())
                    .sourceNodeType(source.type())
                    .targetNodeId(target.id())
                    .targetNodeType(target.type())
                    .relationType(RelationType.valueOf(dto.getType()))
                    .reason(dto.getReason())
                    .build();
            savedRelationships.add(requirementRelationRepository.save(relation));
        }
        return savedRelationships;
    }

    private List<RequirementRelation> saveEvidenceSourceRelationships(
            Project project, Map<String, Evidence> savedEvidence) {

        return savedEvidence.values().stream()
                .map(evidence -> requirementRelationRepository.save(
                        RequirementRelation.builder()
                                .project(project)
                                .sourceNodeId(evidence.getId())
                                .sourceNodeType("EVIDENCE")
                                .targetNodeId(project.getId())
                                .targetNodeType("SOURCE")
                                .relationType(RelationType.EXTRACTED_FROM)
                                .reason("Evidence offsets refer to the original client request.")
                                .build()))
                .toList();
    }

    private void saveInitialBriefVersion(
            Project project,
            AnalysisResponseDTO analysisResponse,
            Map<String, Requirement> requirements,
            Map<String, Evidence> evidence,
            Map<String, Clarification> clarifications,
            List<RequirementRelation> relationships) {

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("projectId", project.getId());
        snapshot.put("versionNumber", 1);
        int majorVersion = 1;
        int minorVersion = 0;
        int patchVersion = 0;
        snapshot.put("majorVersion", majorVersion);
        snapshot.put("minorVersion", minorVersion);
        snapshot.put("patchVersion", patchVersion);
        snapshot.put("versionLabel", BriefVersioningService.versionLabel(
                majorVersion, minorVersion, patchVersion));
        snapshot.put("projectName", project.getName());
        snapshot.put("originalRequest", project.getOriginalRequest());
        snapshot.put("projectOverview", analysisResponse.getProjectOverview());

        List<Map<String, Object>> requirementSnapshots = new ArrayList<>();
        requirements.forEach((tempId, requirement) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", requirement.getId());
            item.put("tempId", tempId);
            item.put("title", requirement.getTitle());
            item.put("description", requirement.getDescription());
            item.put("status", requirement.getStatus());
            item.put("approvalStatus", requirement.getApprovalStatus());
            item.put("active", requirement.isActive());
            item.put("approvedTitle", requirement.getApprovedTitle());
            item.put("approvedDescription", requirement.getApprovedDescription());
            item.put("sourceText", requirement.getSourceText());
            item.put("evidence", evidence.entrySet().stream()
                    .filter(entry -> Objects.equals(
                            entry.getValue().getRequirement().getId(),
                            requirement.getId()))
                    .map(entry -> {
                        Evidence evidenceRecord = entry.getValue();
                        Map<String, Object> evidenceSnapshot =
                                new LinkedHashMap<>();
                        evidenceSnapshot.put("id", evidenceRecord.getId());
                        evidenceSnapshot.put("tempId", entry.getKey());
                        evidenceSnapshot.put("sourceText",
                                evidenceRecord.getSourceText());
                        evidenceSnapshot.put("startOffset",
                                evidenceRecord.getStartOffset());
                        evidenceSnapshot.put("endOffset",
                                evidenceRecord.getEndOffset());
                        evidenceSnapshot.put("lifecycleStatus",
                                evidenceRecord.getLifecycleStatus());
                        return evidenceSnapshot;
                    })
                    .toList());
            requirementSnapshots.add(item);
        });
        snapshot.put("requirements", requirementSnapshots);
        snapshot.put("clarifications", clarifications.entrySet().stream()
                .map(entry -> {
                    Clarification clarification = entry.getValue();
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", clarification.getId());
                    item.put("tempId", entry.getKey());
                    item.put("question", clarification.getQuestion());
                    item.put("context", clarification.getContext());
                    item.put("answer", clarification.getAnswer());
                    item.put("status", clarification.getStatus());
                    return item;
                })
                .toList());
        snapshot.put("conflicts", analysisResponse.getConflicts());
        snapshot.put("suggestedDeliverables",
                toDeliverableSnapshots(analysisResponse, requirements));
        snapshot.put("relationships", relationships.stream()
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
        snapshot.put("scopeChanges", List.of());

        String serializedSnapshot;
        try {
            serializedSnapshot = objectMapper.writeValueAsString(snapshot);
        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "Could not serialize initial brief snapshot", exception);
        }

        briefVersionRepository.save(BriefVersion.builder()
                .project(project)
                .versionNumber(1)
                .majorVersion(majorVersion)
                .minorVersion(minorVersion)
                .patchVersion(patchVersion)
                .snapshot(serializedSnapshot)
                .changeSummary("Initial brief created from client request")
                .build());
    }

    private String truncateCodePoints(String value, int maxCodePoints) {
        int codePointCount = value.codePointCount(0, value.length());
        if (codePointCount <= maxCodePoints) {
            return value;
        }
        return value.substring(0, value.offsetByCodePoints(0, maxCodePoints));
    }

    private String truncateWords(String value, int maxWords) {
        String[] words = value.trim().split("\\s+");
        if (words.length <= maxWords) {
            return String.join(" ", words);
        }
        return String.join(" ", Arrays.copyOf(words, maxWords - 1))
                + " " + words[maxWords - 1] + "...";
    }

    private List<Map<String, Object>> toDeliverableSnapshots(
            AnalysisResponseDTO analysisResponse,
            Map<String, Requirement> requirements) {

        if (analysisResponse.getSuggestedDeliverables() == null) {
            return List.of();
        }

        return analysisResponse.getSuggestedDeliverables().stream()
                .map(deliverable -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("tempId", deliverable.getTempId());
                    item.put("title", deliverable.getTitle());
                    item.put("description", deliverable.getDescription());
                    item.put("basedOn", deliverable.getBasedOn() == null
                            ? List.of()
                            : deliverable.getBasedOn().stream()
                            .map(tempId -> {
                                Requirement requirement = requirements.get(tempId);
                                if (requirement == null) {
                                    throw new IllegalStateException(
                                            "Deliverable references unknown requirement: "
                                                    + tempId
                                    );
                                }
                                return requirement.getId();
                            })
                            .toList());
                    return item;
                })
                .toList();
    }

    private record GraphNode(java.util.UUID id, String type) {
    }

}
