package com.briefready.backend.service;

import com.briefready.backend.entity.*;
import com.briefready.backend.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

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
    private final ScopeChangeRepository scopeChangeRepository;
    private final ProjectRepository projectRepository;
    private final ObjectMapper objectMapper;

    public BriefVersioningService(
            RequirementRepository requirementRepository,
            EvidenceRepository evidenceRepository,
            ClarificationRepository clarificationRepository,
            DecisionRepository decisionRepository,
            RequirementRelationRepository relationRepository,
            BriefVersionRepository briefVersionRepository,
            ScopeChangeRepository scopeChangeRepository,
            ProjectRepository projectRepository,
            ObjectMapper objectMapper) {

        this.requirementRepository = requirementRepository;
        this.evidenceRepository = evidenceRepository;
        this.clarificationRepository = clarificationRepository;
        this.decisionRepository = decisionRepository;
        this.relationRepository = relationRepository;
        this.briefVersionRepository = briefVersionRepository;
        this.scopeChangeRepository = scopeChangeRepository;
        this.projectRepository = projectRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public BriefVersion createNextMajorVersion(
            Project project, String changeSummary) {

        return createVersion(project, changeSummary, VersionIncrement.MAJOR);
    }

    @Transactional
    public BriefVersion createNextMinorVersion(
            Project project, String changeSummary) {

        return createVersion(project, changeSummary, VersionIncrement.MINOR);
    }

    @Transactional
    public BriefVersion createNextPatchVersion(Project project, String changeSummary) {
        return createVersion(project, changeSummary, VersionIncrement.PATCH);
    }

    @Transactional
    public BriefVersion createAdversarialPatch(Project project,String changeSummary,Map<String,Object> patch) {
        Project lockedProject = projectRepository.findByIdForUpdate(project.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Cannot version a missing project: " + project.getId()));
        BriefVersion previous = briefVersionRepository
                .findFirstByProjectIdOrderByVersionNumberDesc(lockedProject.getId())
                .orElse(null);
        if (previous != null && isSameAdversarialPatch(previous, patch)) return previous;
        return createVersion(project, changeSummary, VersionIncrement.PATCH, patch);
    }

    @Transactional(readOnly = true)
    public int latestVersionNumber(UUID projectId) {
        return briefVersionRepository.findFirstByProjectIdOrderByVersionNumberDesc(projectId)
                .map(BriefVersion::getVersionNumber)
                .orElse(0);
    }

    private BriefVersion createVersion(
            Project project,
            String changeSummary,
            VersionIncrement increment) {
        return createVersion(project, changeSummary, increment, null);
    }

    private BriefVersion createVersion(
            Project project,
            String changeSummary,
            VersionIncrement increment,
            Map<String, Object> adversarialPatch) {

        Project lockedProject = projectRepository
                .findByIdForUpdate(project.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Cannot version a missing project: "
                                + project.getId()));

        List<BriefVersion> versions = briefVersionRepository
                .findByProjectIdOrderByVersionNumberDesc(
                        lockedProject.getId());

        BriefVersion previous = versions.isEmpty()
                ? null : versions.get(0);

        int nextVersionNumber = previous == null
                ? 1 : previous.getVersionNumber() + 1;

        int majorVersion;
        int minorVersion;
        int patchVersion;

        if (previous == null) {
            majorVersion = 1;
            minorVersion = 0;
            patchVersion = 0;
        } else if (increment == VersionIncrement.MAJOR) {
            majorVersion = previous.getMajorVersion() + 1;
            minorVersion = 0;
            patchVersion = 0;
        } else if (increment == VersionIncrement.MINOR) {
            majorVersion = previous.getMajorVersion();
            minorVersion = previous.getMinorVersion() + 1;
            patchVersion = 0;
        } else {
            majorVersion = previous.getMajorVersion();
            minorVersion = previous.getMinorVersion();
            patchVersion = previous.getPatchVersion() + 1;
        }

        JsonNode previousSnapshot = readPreviousSnapshot(previous);

        Map<String, Object> snapshot = buildSnapshot(
                lockedProject,
                previousSnapshot,
                nextVersionNumber,
                majorVersion,
                minorVersion,
                patchVersion
        );

        if (previous != null
                && Objects.equals(previous.getChangeSummary(), changeSummary)
                && isSameBriefState(previousSnapshot, snapshot)
                && (adversarialPatch == null || isSameAdversarialPatch(previous, adversarialPatch))) {
            return previous;
        }
        if (adversarialPatch != null) snapshot.put("adversarialPatch", adversarialPatch);

        String serializedSnapshot;

        try {
            serializedSnapshot = objectMapper.writeValueAsString(snapshot);
        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "Could not serialize brief version snapshot",
                    exception
            );
        }

        BriefVersion version = BriefVersion.builder()
                .project(lockedProject)
                .versionNumber(nextVersionNumber)
                .majorVersion(majorVersion)
                .minorVersion(minorVersion)
                .patchVersion(patchVersion)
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
                    "Stored brief version contains invalid JSON",
                    exception
            );
        }
    }

    private Map<String, Object> buildSnapshot(
            Project project,
            JsonNode previousSnapshot,
            int versionNumber,
            int majorVersion,
            int minorVersion,
            int patchVersion) {

        UUID projectId = project.getId();

        List<Evidence> evidence =
                evidenceRepository.findByProjectId(projectId);

        List<Requirement> requirements =
                requirementRepository.findByProjectId(projectId);

        Map<UUID, List<Evidence>> evidenceByRequirement =
                evidence.stream()
                        .filter(item -> item.getRequirement() != null)
                        .collect(Collectors.groupingBy(
                                item -> item.getRequirement().getId()
                        ));

        Map<String, Object> snapshot = new LinkedHashMap<>();

        snapshot.put("projectId", projectId);
        snapshot.put("versionNumber", versionNumber);
        snapshot.put("majorVersion", majorVersion);
        snapshot.put("minorVersion", minorVersion);
        snapshot.put("patchVersion", patchVersion);
        snapshot.put(
                "versionLabel",
                versionLabel(majorVersion, minorVersion, patchVersion)
        );

        snapshot.put("projectName", project.getName());
        snapshot.put("originalRequest", project.getOriginalRequest());

        snapshot.put(
                "projectOverview",
                previousSnapshot != null
                        && previousSnapshot.has("projectOverview")
                        ? previousSnapshot.get("projectOverview")
                        : project.getName()
        );

        snapshot.put(
                "requirements",
                requirements.stream()
                        .map(requirement -> {
                            Map<String, Object> item =
                                    new LinkedHashMap<>();

                            item.put("id", requirement.getId());
                            item.put("title", requirement.getTitle());
                            item.put(
                                    "description",
                                    requirement.getDescription()
                            );
                            item.put("status", requirement.getStatus());
                            item.put(
                                    "approvalStatus",
                                    requirement.getApprovalStatus()
                            );
                            item.put("active", requirement.isActive());
                            item.put(
                                    "sourceText",
                                    requirement.getSourceText()
                            );
                            item.put(
                                    "approvedTitle",
                                    requirement.getApprovedTitle()
                            );
                            item.put(
                                    "approvedDescription",
                                    requirement.getApprovedDescription()
                            );

                            item.put(
                                    "evidence",
                                    evidenceByRequirement
                                            .getOrDefault(
                                                    requirement.getId(),
                                                    List.of()
                                            )
                                            .stream()
                                            .map(this::evidenceSnapshot)
                                            .toList()
                            );

                            return item;
                        })
                        .toList()
        );

        snapshot.put(
                "clarifications",
                clarificationRepository.findByProjectId(projectId)
                        .stream()
                        .map(clarification -> {
                            Map<String, Object> item =
                                    new LinkedHashMap<>();

                            item.put("id", clarification.getId());
                            item.put(
                                    "question",
                                    clarification.getQuestion()
                            );
                            item.put("context", clarification.getContext());
                            item.put("answer", clarification.getAnswer());
                            item.put("status", clarification.getStatus());
                            item.put(
                                    "requirementId",
                                    clarification.getRequirement() == null
                                            ? null
                                            : clarification.getRequirement()
                                            .getId()
                            );

                            return item;
                        })
                        .toList()
        );

        snapshot.put(
                "decisions",
                decisionRepository.findByProjectId(projectId)
                        .stream()
                        .map(decision -> {
                            Map<String, Object> item =
                                    new LinkedHashMap<>();

                            item.put("id", decision.getId());
                            item.put(
                                    "clarificationId",
                                    decision.getClarification() == null
                                            ? null
                                            : decision.getClarification()
                                            .getId()
                            );
                            item.put(
                                    "decisionText",
                                    decision.getDecisionText()
                            );
                            item.put(
                                    "approvalStatus",
                                    decision.getApprovalStatus()
                            );
                            item.put("createdAt", decision.getCreatedAt());

                            return item;
                        })
                        .toList()
        );

        snapshot.put(
                "conflicts",
                previousSnapshot != null
                        && previousSnapshot.has("conflicts")
                        ? previousSnapshot.get("conflicts")
                        : List.of()
        );

        snapshot.put(
                "suggestedDeliverables",
                suggestedDeliverables(
                        previousSnapshot,
                        requirements.stream()
                                .filter(Requirement::isActive)
                                .map(Requirement::getId)
                                .collect(Collectors.toSet())
                )
        );

        snapshot.put(
                "relationships",
                relationRepository.findByProjectId(projectId)
                        .stream()
                        .map(relation -> {
                            Map<String, Object> item =
                                    new LinkedHashMap<>();

                            item.put("id", relation.getId());
                            item.put(
                                    "sourceNodeId",
                                    relation.getSourceNodeId()
                            );
                            item.put(
                                    "sourceNodeType",
                                    relation.getSourceNodeType()
                            );
                            item.put(
                                    "targetNodeId",
                                    relation.getTargetNodeId()
                            );
                            item.put(
                                    "targetNodeType",
                                    relation.getTargetNodeType()
                            );
                            item.put(
                                    "relationType",
                                    relation.getRelationType()
                            );
                            item.put("reason", relation.getReason());

                            return item;
                        })
                        .toList()
        );

        snapshot.put(
                "scopeChanges",
                scopeChangeRepository
                        .findByProjectIdOrderByCreatedAtDesc(projectId)
                        .stream()
                        .map(change -> {
                            Map<String, Object> item =
                                    new LinkedHashMap<>();

                            item.put("id", change.getId());
                            item.put(
                                    "changeType",
                                    change.getChangeType()
                            );
                            item.put("title", change.getTitle());
                            item.put(
                                    "description",
                                    change.getDescription()
                            );
                            item.put(
                                    "originalText",
                                    change.getOriginalText()
                            );
                            item.put(
                                    "proposedText",
                                    change.getProposedText()
                            );
                            item.put(
                                    "newClientRequest",
                                    change.getNewClientRequest()
                            );
                            item.put("reason", change.getReason());
                            item.put(
                                    "affectedRequirementIds",
                                    change.getAffectedRequirementIds()
                            );
                            item.put(
                                    "reviewStatus",
                                    change.getReviewStatus()
                            );
                            item.put(
                                    "requirementReviewStatus",
                                    change.getRequirementReviewStatus()
                            );
                            item.put(
                                    "removalReviewStatus",
                                    change.getRemovalReviewStatus()
                            );
                            item.put(
                                    "resultingRequirementId",
                                    change.getResultingRequirement() == null
                                            ? null
                                            : change.getResultingRequirement()
                                            .getId()
                            );
                            item.put("createdAt", change.getCreatedAt());
                            item.put("reviewedAt", change.getReviewedAt());
                            item.put(
                                    "removalReviewedAt",
                                    change.getRemovalReviewedAt()
                            );

                            item.put(
                                    "evidence",
                                    evidenceRepository
                                            .findByScopeChangeId(change.getId())
                                            .stream()
                                            .map(this::evidenceSnapshot)
                                            .toList()
                            );

                            return item;
                        })
                        .toList()
        );

        return snapshot;
    }

    private Map<String, Object> evidenceSnapshot(Evidence evidence) {

        Map<String, Object> item = new LinkedHashMap<>();

        item.put("id", evidence.getId());
        item.put("sourceText", evidence.getSourceText());
        item.put("startOffset", evidence.getStartOffset());
        item.put("endOffset", evidence.getEndOffset());

        item.put(
                "requirementId",
                evidence.getRequirement() == null
                        ? null
                        : evidence.getRequirement().getId()
        );

        item.put(
                "scopeChangeId",
                evidence.getScopeChange() == null
                        ? null
                        : evidence.getScopeChange().getId()
        );

        item.put("lifecycleStatus", evidence.getLifecycleStatus());

        return item;
    }

    public static String versionLabel(
            Integer majorVersion,
            Integer minorVersion,
            Integer patchVersion) {
        return majorVersion + "." + minorVersion + "." + patchVersion;
    }

    private boolean isSameBriefState(JsonNode previousSnapshot, Map<String, Object> nextSnapshot) {
        if (!(previousSnapshot instanceof ObjectNode previousObject)) return false;
        try {
            ObjectNode previous = previousObject.deepCopy();
            ObjectNode next = (ObjectNode) objectMapper.readTree(
                    objectMapper.writeValueAsString(nextSnapshot));
            normalizeVersionMetadata(previous);
            normalizeVersionMetadata(next);
            return previous.equals(next);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not compare brief version snapshots", exception);
        }
    }

    private boolean isSameAdversarialPatch(BriefVersion previous, Map<String, Object> patch) {
        try {
            JsonNode previousSnapshot = objectMapper.readTree(previous.getSnapshot());
            JsonNode previousPatch = previousSnapshot.get("adversarialPatch");
            JsonNode requestedPatch = objectMapper.readTree(objectMapper.writeValueAsString(patch));
            return previousPatch != null && previousPatch.equals(requestedPatch);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not compare adversarial brief patches", exception);
        }
    }

    private void normalizeVersionMetadata(ObjectNode snapshot) {
        snapshot.remove("versionNumber");
        snapshot.remove("majorVersion");
        snapshot.remove("minorVersion");
        snapshot.remove("patchVersion");
        snapshot.remove("versionLabel");
        snapshot.remove("adversarialPatch");
    }

    private enum VersionIncrement { MAJOR, MINOR, PATCH }

    private List<Map<String, Object>> suggestedDeliverables(
            JsonNode previousSnapshot,
            Set<UUID> currentRequirementIds) {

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
                                "Stored deliverable has an invalid requirement reference"
                        );
                    }

                    try {
                        requirementId = UUID.fromString(
                                reference.asString()
                        );
                    } catch (IllegalArgumentException exception) {
                        throw new IllegalStateException(
                                "Stored deliverable has an invalid requirement reference",
                                exception
                        );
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
                : value.substring(
                0,
                value.offsetByCodePoints(0, maximum)
        );
    }
}
