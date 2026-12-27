package com.briefready.backend.service;

import com.briefready.backend.dto.request.AdversarialFindingReviewRequest;
import com.briefready.backend.dto.response.AdversarialFindingResponseDTO;
import com.briefready.backend.dto.response.AdversarialFindingReviewEventDTO;
import com.briefready.backend.entity.AdversarialFindingReviewEvent;
import com.briefready.backend.enums.AdversarialReviewStatus;
import com.briefready.backend.exception.ResourceConflictException;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.*;
import com.briefready.backend.security.AuthenticatedUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.util.*;

@Service
public class AdversarialFindingReviewService {
    private final AdversarialFindingRepository findings;
    private final AdversarialFindingReviewEventRepository events;
    private final AdversarialRunRepository runs;
    private final UserAccountRepository users;
    private final ObjectMapper mapper;
    private final AdversarialIntegrityService integrity;

    public AdversarialFindingReviewService(AdversarialFindingRepository findings,
            AdversarialFindingReviewEventRepository events, AdversarialRunRepository runs,
            UserAccountRepository users, ObjectMapper mapper, AdversarialIntegrityService integrity) {
        this.findings=findings; this.events=events; this.runs=runs; this.users=users; this.mapper=mapper; this.integrity=integrity;
    }

    @Transactional
    public AdversarialFindingResponseDTO review(UUID projectId, UUID runId, UUID findingId,
            AdversarialFindingReviewRequest request, AuthenticatedUser actor) {
        if (request.status()==AdversarialReviewStatus.ADDRESSED && (request.resolution()==null || request.resolution().isBlank()))
            throw new ResourceConflictException("A human-approved resolution is required to mark a finding addressed.");
        if (request.status()==AdversarialReviewStatus.PENDING) throw new ResourceConflictException("Choose an explicit review decision.");
        if (runs.findByIdAndProjectId(runId, projectId).isEmpty()) throw new ResourceNotFoundException("Adversarial run was not found");
        var finding=findings.findByIdAndRunId(findingId,runId)
                .orElseThrow(()->new ResourceNotFoundException("Finding was not found"));
        if (request.severity()!=null || request.likelihood()!=null) {
            String severity=request.severity()==null?finding.getSeverity():request.severity();
            String likelihood=request.likelihood()==null?finding.getLikelihood():request.likelihood();
            if (!Set.of("LOW","MEDIUM","HIGH").contains(severity) || !Set.of("LOW","MEDIUM","HIGH").contains(likelihood))
                throw new ResourceConflictException("Severity and likelihood must be LOW, MEDIUM, or HIGH.");
            finding.setSeverity(severity); finding.setLikelihood(likelihood);
            finding.setPriority(integrity.derivePriority(severity,likelihood));
        }
        finding.setReviewStatus(request.status());
        finding.setResolution(request.status()==AdversarialReviewStatus.ADDRESSED?request.resolution().trim():null);
        var user=users.findById(actor.id()).orElseThrow(()->new ResourceNotFoundException("User was not found"));
        events.save(AdversarialFindingReviewEvent.builder().finding(finding).actor(user)
                .status(request.status().name()).resolution(finding.getResolution()).build());
        return response(finding);
    }

    @Transactional(readOnly=true)
    public List<AdversarialFindingReviewEventDTO> history(UUID projectId,UUID runId,UUID findingId){
        if(runs.findByIdAndProjectId(runId,projectId).isEmpty())throw new ResourceNotFoundException("Adversarial run was not found");
        if(findings.findByIdAndRunId(findingId,runId).isEmpty())throw new ResourceNotFoundException("Finding was not found");
        return events.findByFindingIdOrderByCreatedAtAsc(findingId).stream().map(event->
                new AdversarialFindingReviewEventDTO(event.getId(),event.getActor().getId(),event.getActor().getEmail(),
                        event.getStatus(),event.getResolution(),event.getCreatedAt())).toList();
    }

    private AdversarialFindingResponseDTO response(com.briefready.backend.entity.AdversarialFinding f) {
        return new AdversarialFindingResponseDTO(f.getId(), f.getRun().getId(), f.getAnalyst(), f.getTitle(),
                f.getFailureScenario(), uuidList(f.getAffectedRequirementIds()), list(f.getEvidence()), f.getSeverity(),
                f.getLikelihood(),f.getConfidence(),f.getPriority(),f.getRiskBasis(),list(f.getAssumptions()),
                list(f.getOpenQuestions()),f.getSuggestedMitigation(),f.getReviewStatus(),f.getResolution(),
                list(f.getAnalysts()),list(f.getOriginalOutput()),f.getCreatedAt());
    }
    private List<String> list(String json) {
        try { var root=mapper.readTree(json); List<String> result=new ArrayList<>();
            if(root!=null&&root.isArray()) root.forEach(item->result.add(item.isTextual()?item.asString():item.toString()));
            return result;
        } catch(JacksonException e){throw new IllegalStateException("Stored finding is invalid",e);}
    }
    private List<UUID> uuidList(String json) { return list(json).stream().map(UUID::fromString).toList(); }
}
