package com.briefready.backend.service;

import com.briefready.backend.util.UtcDateTime;

import com.briefready.backend.dto.request.AdversarialFindingReviewRequest;
import com.briefready.backend.dto.request.AdversarialResolutionBatchRequest;
import com.briefready.backend.dto.response.AdversarialFindingResponseDTO;
import com.briefready.backend.dto.response.AdversarialFindingReviewEventDTO;
import com.briefready.backend.entity.AdversarialFindingReviewEvent;
import com.briefready.backend.entity.UserAccount;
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
    private final BriefVersioningService versioning;
    private final AdversarialStalenessService staleness;

    public AdversarialFindingReviewService(AdversarialFindingRepository findings,
            AdversarialFindingReviewEventRepository events, AdversarialRunRepository runs,
            UserAccountRepository users, ObjectMapper mapper, AdversarialIntegrityService integrity,
            BriefVersioningService versioning,AdversarialStalenessService staleness) {
        this.findings=findings; this.events=events; this.runs=runs; this.users=users; this.mapper=mapper; this.integrity=integrity;
        this.versioning=versioning;this.staleness=staleness;
    }

    @Transactional
    public AdversarialFindingResponseDTO review(UUID projectId, UUID runId, UUID findingId,
            AdversarialFindingReviewRequest request, AuthenticatedUser actor) {
        if (request.responseOnly()) {
            if (request.explanation() == null || request.explanation().isBlank())
                throw new ResourceConflictException("A non-empty human response is required.");
            if (runs.findByIdAndProjectId(runId, projectId).isEmpty())
                throw new ResourceNotFoundException("Adversarial run was not found");
            var finding=findings.findByIdAndRunIdForUpdate(findingId,runId)
                    .orElseThrow(()->new ResourceNotFoundException("Finding was not found"));
            if (finding.getReviewStatus() == AdversarialReviewStatus.PENDING
                    || finding.getReviewStatus() != request.status())
                throw new ResourceConflictException("A response must be attached to the finding's current review decision.");
            var user=users.findById(actor.id()).orElseThrow(()->new ResourceNotFoundException("User was not found"));
            recordProjectHistoryEvent(finding.getRun().getProject(), finding, user,
                    "RESPONSE", finding.getReviewStatus().name(), request.explanation().trim(),
                    "Human response added to adversarial finding: " + finding.getTitle());
            return response(finding);
        }
        if (request.status()==AdversarialReviewStatus.ADDRESSED && (request.resolution()==null || request.resolution().isBlank()))
            throw new ResourceConflictException("A human-approved resolution is required to mark a finding addressed.");
        if (request.status()==AdversarialReviewStatus.PENDING) throw new ResourceConflictException("Choose an explicit review decision.");
        if(request.status()==AdversarialReviewStatus.ADDRESSED) {
            if (request.severity()!=null || request.likelihood()!=null) {
                var finding=findings.findByIdAndRunIdForUpdate(findingId,runId)
                        .orElseThrow(()->new ResourceNotFoundException("Finding was not found"));
                String severity=request.severity()==null?finding.getSeverity():request.severity();
                String likelihood=request.likelihood()==null?finding.getLikelihood():request.likelihood();
                if (!Set.of("LOW","MEDIUM","HIGH").contains(severity) || !Set.of("LOW","MEDIUM","HIGH").contains(likelihood))
                    throw new ResourceConflictException("Severity and likelihood must be LOW, MEDIUM, or HIGH.");
                finding.setSeverity(severity);finding.setLikelihood(likelihood);
                finding.setPriority(integrity.derivePriority(severity,likelihood));
            }
            return resolveBatch(projectId,runId,List.of(new AdversarialResolutionBatchRequest.Item(findingId,request.resolution())),actor).getFirst();
        }
        if (runs.findByIdAndProjectId(runId, projectId).isEmpty()) throw new ResourceNotFoundException("Adversarial run was not found");
        var finding=findings.findByIdAndRunIdForUpdate(findingId,runId)
                .orElseThrow(()->new ResourceNotFoundException("Finding was not found"));
        String response=request.explanation()==null?request.resolution():request.explanation();
        if(response!=null&&response.isBlank())response=null;
        if (request.severity()!=null || request.likelihood()!=null) {
            String severity=request.severity()==null?finding.getSeverity():request.severity();
            String likelihood=request.likelihood()==null?finding.getLikelihood():request.likelihood();
            if (!Set.of("LOW","MEDIUM","HIGH").contains(severity) || !Set.of("LOW","MEDIUM","HIGH").contains(likelihood))
                throw new ResourceConflictException("Severity and likelihood must be LOW, MEDIUM, or HIGH.");
            finding.setSeverity(severity); finding.setLikelihood(likelihood);
            finding.setPriority(integrity.derivePriority(severity,likelihood));
        }
        finding.setReviewStatus(request.status());
        finding.setResolution(null);
        finding.setResolutionBriefVersion(null);
        finding.setResolutionActor(null);
        finding.setResolutionAt(null);
        var user=users.findById(actor.id()).orElseThrow(()->new ResourceNotFoundException("User was not found"));
        String decision = request.status().name().toLowerCase(Locale.ROOT);
        decision = Character.toUpperCase(decision.charAt(0)) + decision.substring(1);
        recordProjectHistoryEvent(finding.getRun().getProject(), finding, user,
                "DECISION", request.status().name(), response,
                "Adversarial finding " + decision + ": " + finding.getTitle());
        return response(finding);
    }

    @Transactional
    public List<AdversarialFindingResponseDTO> resolveBatch(UUID projectId,UUID runId,
            List<AdversarialResolutionBatchRequest.Item> resolutions,AuthenticatedUser actor){
        if(resolutions==null||resolutions.isEmpty())throw new ResourceConflictException("Add at least one human-approved resolution.");
        var run=runs.findByIdAndProjectId(runId,projectId).orElseThrow(()->new ResourceNotFoundException("Adversarial run was not found"));
        Set<UUID> unique=new HashSet<>();
        for(var item:resolutions){
            if(item.resolution()==null||item.resolution().isBlank()||!unique.add(item.findingId()))
                throw new ResourceConflictException("Each finding needs one non-empty resolution.");
        }
        Map<UUID,com.briefready.backend.entity.AdversarialFinding> findingsById=new HashMap<>();
        resolutions.stream().map(AdversarialResolutionBatchRequest.Item::findingId)
                .sorted(Comparator.comparing(UUID::toString)).forEach(id -> findingsById.put(id,
                        findings.findByIdAndRunIdForUpdate(id,runId)
                                .orElseThrow(()->new ResourceNotFoundException("Finding was not found"))));
        List<com.briefready.backend.entity.AdversarialFinding> requestedFindings=new ArrayList<>();
        List<com.briefready.backend.entity.AdversarialFinding> changedFindings=new ArrayList<>();
        Map<UUID,String> resolutionByFinding=new HashMap<>();
        for(var item:resolutions){
            var finding=findingsById.get(item.findingId());
            String resolution=item.resolution().trim();
            if(finding.getReviewStatus()==AdversarialReviewStatus.REJECTED)
                throw new ResourceConflictException("A rejected finding cannot be marked addressed.");
            requestedFindings.add(finding);
            resolutionByFinding.put(finding.getId(),resolution);
            if(finding.getReviewStatus()!=AdversarialReviewStatus.ADDRESSED
                    || !Objects.equals(finding.getResolution(),resolution))
                changedFindings.add(finding);
        }
        if(changedFindings.isEmpty()) return requestedFindings.stream().map(this::response).toList();
        var user=users.findById(actor.id()).orElseThrow(()->new ResourceNotFoundException("User was not found"));
        var approvedAt=UtcDateTime.now();
        List<Map<String,Object>> patchResolutions=changedFindings.stream().map(finding->{
            Map<String,Object> entry=new LinkedHashMap<>();entry.put("findingId",finding.getId());entry.put("resolution",resolutionByFinding.get(finding.getId()));return entry;
        }).toList();
        Map<String,Object> patch=new LinkedHashMap<>();patch.put("patchType","ADVERSARIAL_RESOLUTION");patch.put("runId",runId);
        patch.put("findingIds",changedFindings.stream().map(com.briefready.backend.entity.AdversarialFinding::getId).toList());
        patch.put("resolutions",patchResolutions);patch.put("approvedByUserId",actor.id());patch.put("approvedAt",approvedAt);
        var version=versioning.createAdversarialPatch(run.getProject(),"Adversarial findings addressed: "+changedFindings.size(),patch);
        for(var finding:changedFindings){
            String resolution=resolutionByFinding.get(finding.getId());
            finding.setReviewStatus(AdversarialReviewStatus.ADDRESSED);finding.setResolution(resolution);
            finding.setResolutionBriefVersion(version);finding.setResolutionActor(user);finding.setResolutionAt(approvedAt);
            events.save(AdversarialFindingReviewEvent.builder().finding(finding).actor(user)
                    .briefVersion(version).eventType("DECISION").status(AdversarialReviewStatus.ADDRESSED.name())
                    .resolution(resolution).createdAt(approvedAt).build());
        }
        findings.saveAll(changedFindings);
        staleness.markProjectStale(projectId,"The brief received an adversarial resolution patch.");
        return requestedFindings.stream().map(this::response).toList();
    }

    @Transactional(readOnly=true)
    public List<AdversarialFindingReviewEventDTO> history(UUID projectId,UUID runId,UUID findingId){
        if(runs.findByIdAndProjectId(runId,projectId).isEmpty())throw new ResourceNotFoundException("Adversarial run was not found");
        if(findings.findByIdAndRunId(findingId,runId).isEmpty())throw new ResourceNotFoundException("Finding was not found");
        return events.findByFindingIdOrderByCreatedAtAsc(findingId).stream().map(event->
                new AdversarialFindingReviewEventDTO(event.getId(),event.getActor().getId(),event.getActor().getEmail(),
                        event.getEventType()==null?"DECISION":event.getEventType(),event.getStatus(),event.getResolution(),
                        event.getCreatedAt(),event.getResolution(),
                        event.getBriefVersion()==null?null:event.getBriefVersion().getId())).toList();
    }

    private void recordProjectHistoryEvent(com.briefready.backend.entity.Project project,
            com.briefready.backend.entity.AdversarialFinding finding, UserAccount actor,
            String eventType, String status, String text, String changeSummary) {
        AdversarialFindingReviewEvent event = events.saveAndFlush(AdversarialFindingReviewEvent.builder()
                .finding(finding).actor(actor).eventType(eventType).status(status).resolution(text).build());
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("patchType", "ADVERSARIAL_REVIEW_EVENT");
        patch.put("eventId", event.getId());
        patch.put("eventType", eventType);
        patch.put("status", status);
        patch.put("findingId", finding.getId());
        patch.put("findingTitle", finding.getTitle());
        patch.put("actorUserId", actor.getId());
        patch.put("actorName", actor.getDisplayName());
        patch.put("text", text);
        patch.put("createdAt", event.getCreatedAt());
        event.setBriefVersion(versioning.createAdversarialPatch(project, changeSummary, patch));
        events.save(event);
    }

    private AdversarialFindingResponseDTO response(com.briefready.backend.entity.AdversarialFinding f) {
        return new AdversarialFindingResponseDTO(f.getId(), f.getRun().getId(), f.getAnalyst(), f.getTitle(),
                f.getFailureScenario(), uuidList(f.getAffectedRequirementIds()), f.getSeverity(),
                f.getLikelihood(),f.getConfidence(),f.getPriority(),f.getRiskBasis(),list(f.getAssumptions()),
                list(f.getOpenQuestions()),f.getSuggestedMitigation(),f.getReviewStatus(),f.getResolution(),
                f.getResolutionBriefVersion()==null?null:f.getResolutionBriefVersion().getId(),
                f.getResolutionActor()==null?null:f.getResolutionActor().getId(),f.getResolutionAt(),
                list(f.getAnalysts()),f.getCreatedAt());
    }
    private List<String> list(String json) {
        try { var root=mapper.readTree(json); List<String> result=new ArrayList<>();
            if(root!=null&&root.isArray()) root.forEach(item->result.add(item.isTextual()?item.asString():item.toString()));
            return result;
        } catch(JacksonException e){throw new IllegalStateException("Stored finding is invalid",e);}
    }
    private List<UUID> uuidList(String json) { return list(json).stream().map(UUID::fromString).toList(); }
}
