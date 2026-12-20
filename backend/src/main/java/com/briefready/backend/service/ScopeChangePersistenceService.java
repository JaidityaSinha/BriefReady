package com.briefready.backend.service;

import com.briefready.backend.dto.response.ScopeChangeResponseDTO;
import com.briefready.backend.dto.response.ScopeDriftChangeDTO;
import com.briefready.backend.entity.Project;
import com.briefready.backend.entity.Requirement;
import com.briefready.backend.entity.ScopeChange;
import com.briefready.backend.enums.ScopeChangeReviewStatus;
import com.briefready.backend.enums.ScopeChangeType;
import com.briefready.backend.enums.ScopeImpact;
import com.briefready.backend.exception.ResourceConflictException;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.ProjectRepository;
import com.briefready.backend.repository.ScopeChangeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ScopeChangePersistenceService {

    private final ProjectRepository projectRepository;
    private final ScopeChangeRepository scopeChangeRepository;
    private final ObjectMapper objectMapper;

    public ScopeChangePersistenceService(
            ProjectRepository projectRepository,
            ScopeChangeRepository scopeChangeRepository,
            ObjectMapper objectMapper) {
        this.projectRepository = projectRepository;
        this.scopeChangeRepository = scopeChangeRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public List<ScopeChangeResponseDTO> persistPendingChanges(
            UUID projectId,
            String newClientRequest,
            List<ScopeDriftChangeDTO> aiChanges,
            Map<UUID, Requirement> approvedRequirements) {

        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Project " + projectId + " was not found"));
        List<ScopeChange> records = new ArrayList<>();
        for (ScopeDriftChangeDTO aiChange : aiChanges) {
            List<UUID> affectedIds = aiChange.getAffectedRequirementIds().stream()
                    .map(UUID::fromString)
                    .toList();
            String originalText = affectedIds.stream()
                    .map(approvedRequirements::get)
                    .map(requirement -> requirement.getTitle()
                            + (requirement.getDescription() == null
                            || requirement.getDescription().isBlank()
                            ? "" : "\n" + requirement.getDescription()))
                    .collect(Collectors.joining("\n\n"));
            String proposedText = ScopeChangeType.valueOf(aiChange.getChangeType())
                    == ScopeChangeType.REMOVED
                    ? null
                    : aiChange.getTitle() + "\n" + aiChange.getDescription();

            records.add(ScopeChange.builder()
                    .project(project)
                    .changeType(ScopeChangeType.valueOf(aiChange.getChangeType()))
                    .title(aiChange.getTitle())
                    .description(aiChange.getDescription())
                    .affectedRequirementIds(serializeAffectedIds(affectedIds))
                    .impact(ScopeImpact.valueOf(aiChange.getImpact()))
                    .originalText(originalText.isBlank() ? null : originalText)
                    .proposedText(proposedText)
                    .newClientRequest(newClientRequest)
                    .reason(aiChange.getReason())
                    .reviewStatus(ScopeChangeReviewStatus.PENDING)
                    .build());
        }

        return scopeChangeRepository.saveAll(records).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ScopeChangeResponseDTO> getProjectChanges(UUID projectId) {
        ensureProjectExists(projectId);
        return scopeChangeRepository
                .findByProjectIdOrderByCreatedAtDesc(projectId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public ScopeChangeResponseDTO reviewChange(
            UUID projectId, UUID changeId, ScopeChangeReviewStatus reviewStatus) {

        ScopeChange change = scopeChangeRepository
                .findByIdAndProjectId(changeId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Scope change " + changeId + " was not found"));
        if (change.getReviewStatus() != ScopeChangeReviewStatus.PENDING) {
            throw new ResourceConflictException(
                    "This scope change has already been reviewed");
        }

        change.setReviewStatus(reviewStatus);
        change.setReviewedAt(LocalDateTime.now());
        return toResponse(scopeChangeRepository.save(change));
    }

    private void ensureProjectExists(UUID projectId) {
        if (!projectRepository.existsById(projectId)) {
            throw new ResourceNotFoundException(
                    "Project " + projectId + " was not found");
        }
    }

    private String serializeAffectedIds(List<UUID> affectedIds) {
        try {
            return objectMapper.writeValueAsString(affectedIds);
        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "Could not serialize affected scope requirement IDs", exception);
        }
    }

    private ScopeChangeResponseDTO toResponse(ScopeChange change) {
        return ScopeChangeResponseDTO.builder()
                .id(change.getId())
                .projectId(change.getProject().getId())
                .changeType(change.getChangeType())
                .title(change.getTitle())
                .description(change.getDescription())
                .affectedRequirementIds(readAffectedIds(
                        change.getAffectedRequirementIds()))
                .impact(change.getImpact())
                .originalText(change.getOriginalText())
                .proposedText(change.getProposedText())
                .newClientRequest(change.getNewClientRequest())
                .reason(change.getReason())
                .reviewStatus(change.getReviewStatus())
                .createdAt(change.getCreatedAt())
                .reviewedAt(change.getReviewedAt())
                .build();
    }

    private List<UUID> readAffectedIds(String serializedIds) {
        try {
            JsonNode ids = objectMapper.readTree(serializedIds);
            List<UUID> result = new ArrayList<>();
            for (JsonNode id : ids) {
                result.add(UUID.fromString(id.asString()));
            }
            return result;
        } catch (JacksonException | IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "Stored scope change contains invalid requirement IDs", exception);
        }
    }
}
