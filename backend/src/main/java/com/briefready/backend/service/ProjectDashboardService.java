package com.briefready.backend.service;

import com.briefready.backend.dto.response.ProjectDashboardItemDTO;
import com.briefready.backend.entity.Project;
import com.briefready.backend.enums.ApprovalStatus;
import com.briefready.backend.enums.ClarificationStatus;
import com.briefready.backend.enums.ScopeChangeReviewStatus;
import com.briefready.backend.repository.ClarificationRepository;
import com.briefready.backend.repository.ProjectRepository;
import com.briefready.backend.repository.RequirementRepository;
import com.briefready.backend.repository.ScopeChangeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ProjectDashboardService {

    private static final List<ClarificationStatus> OPEN_CLARIFICATION_STATUSES =
            List.of(ClarificationStatus.OPEN, ClarificationStatus.ANSWERED);

    private final ProjectRepository projectRepository;
    private final RequirementRepository requirementRepository;
    private final ClarificationRepository clarificationRepository;
    private final ScopeChangeRepository scopeChangeRepository;

    public ProjectDashboardService(
            ProjectRepository projectRepository,
            RequirementRepository requirementRepository,
            ClarificationRepository clarificationRepository,
            ScopeChangeRepository scopeChangeRepository) {
        this.projectRepository = projectRepository;
        this.requirementRepository = requirementRepository;
        this.clarificationRepository = clarificationRepository;
        this.scopeChangeRepository = scopeChangeRepository;
    }

    @Transactional(readOnly = true)
    public List<ProjectDashboardItemDTO> getDashboard() {
        return projectRepository.findByDeletedAtIsNullOrderByUpdatedAtDesc().stream()
                .map(this::toDashboardItem)
                .toList();
    }

    private ProjectDashboardItemDTO toDashboardItem(Project project) {
        return ProjectDashboardItemDTO.builder()
                .id(project.getId())
                .name(project.getName())
                .updatedAt(project.getUpdatedAt())
                .requirementCount(requirementRepository.countByProjectIdAndActiveTrue(
                        project.getId()))
                .pendingApprovalCount(requirementRepository
                        .countByProjectIdAndActiveTrueAndApprovalStatus(
                                project.getId(), ApprovalStatus.PENDING))
                .openClarificationCount(clarificationRepository
                        .countByProjectIdAndStatusIn(
                                project.getId(), OPEN_CLARIFICATION_STATUSES))
                .pendingScopeChangeCount(scopeChangeRepository
                        .countByProjectIdAndReviewStatus(
                                project.getId(),
                                ScopeChangeReviewStatus.PENDING))
                .build();
    }
}
