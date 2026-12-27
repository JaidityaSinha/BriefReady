package com.briefready.backend.service;

import com.briefready.backend.dto.request.AdversarialCorrelationRequestDTO;
import com.briefready.backend.dto.response.AdversarialCorrelationResponseDTO;
import com.briefready.backend.entity.AdversarialFinding;
import com.briefready.backend.entity.AdversarialFindingRelationship;
import com.briefready.backend.repository.AdversarialFindingRelationshipRepository;
import com.briefready.backend.repository.AdversarialFindingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AdversarialFindingCorrelationService {
    private final AdversarialFindingRepository findings;
    private final AdversarialFindingRelationshipRepository relationships;
    private final AiServiceClient ai;
    private final ObjectMapper mapper;

    public AdversarialFindingCorrelationService(AdversarialFindingRepository findings,
            AdversarialFindingRelationshipRepository relationships, AiServiceClient ai, ObjectMapper mapper) {
        this.findings=findings; this.relationships=relationships; this.ai=ai; this.mapper=mapper;
    }

    @Transactional
    public void correlate(UUID runId) {
        List<AdversarialFinding> items=findings.findByRunIdAndMergedIntoFindingIdIsNullOrderByCreatedAtAsc(runId);
        if (items.size()<2) return;
        List<AdversarialCorrelationRequestDTO.FindingCandidate> candidates=items.stream().map(item ->
                new AdversarialCorrelationRequestDTO.FindingCandidate(item.getId().toString(), item.getTitle(),
                        item.getFailureScenario(), strings(item.getAffectedRequirementIds()))).toList();
        AdversarialCorrelationResponseDTO response;
        try { response=ai.correlateAdversarialFindings(new AdversarialCorrelationRequestDTO(candidates)); }
        catch (RuntimeException unavailable) { return; }
        if(response==null||response.relationships()==null)return;
        Map<UUID,AdversarialFinding> byId=items.stream().collect(Collectors.toMap(AdversarialFinding::getId,item->item));
        Set<String> seen=new HashSet<>();
        for (var relation: response.relationships()) {
            UUID left,right;
            try { left=UUID.fromString(relation.leftId()); right=UUID.fromString(relation.rightId()); }
            catch (RuntimeException ignored) { continue; }
            AdversarialFinding a=root(byId.get(left),byId), b=root(byId.get(right),byId);
            if (a==null || b==null || a.getId().equals(b.getId()) || !Set.of("DUPLICATE","RELATED","INDEPENDENT").contains(relation.type())) continue;
            String key=a.getId()+":"+b.getId();
            if (!seen.add(key)) continue;
            if (relationships.existsBySourceFindingIdAndTargetFindingId(a.getId(),b.getId())
                    || relationships.existsBySourceFindingIdAndTargetFindingId(b.getId(),a.getId())) continue;
            if ("DUPLICATE".equals(relation.type())) merge(a,b);
            relationships.save(AdversarialFindingRelationship.builder().sourceFinding(a).targetFinding(b)
                    .relationshipType(relation.type()).reason(relation.reason()).build());
        }
    }

    private AdversarialFinding root(AdversarialFinding finding,Map<UUID,AdversarialFinding> byId){
        if(finding==null)return null;
        AdversarialFinding current=finding;
        Set<UUID> visited=new HashSet<>();
        while(current.getMergedIntoFindingId()!=null&&visited.add(current.getId())){
            AdversarialFinding next=byId.get(current.getMergedIntoFindingId());
            if(next==null)break;
            current=next;
        }
        return current;
    }

    private void merge(AdversarialFinding canonical, AdversarialFinding duplicate) {
        List<String> analysts=new ArrayList<>(strings(canonical.getAnalysts()));
        analysts.addAll(strings(duplicate.getAnalysts()));
        canonical.setAnalysts(json(analysts.stream().distinct().toList()));
        List<String> originals=new ArrayList<>(strings(canonical.getOriginalOutput()));
        originals.addAll(strings(duplicate.getOriginalOutput()));
        canonical.setOriginalOutput(json(originals));
        canonical.setAffectedRequirementIds(json(union(strings(canonical.getAffectedRequirementIds()),
                strings(duplicate.getAffectedRequirementIds()))));
        canonical.setEvidence(json(union(strings(canonical.getEvidence()),strings(duplicate.getEvidence()))));
        canonical.setAssumptions(json(union(strings(canonical.getAssumptions()),strings(duplicate.getAssumptions()))));
        canonical.setOpenQuestions(json(union(strings(canonical.getOpenQuestions()),strings(duplicate.getOpenQuestions()))));
        canonical.setSeverity(riskLevel(canonical.getSeverity(),duplicate.getSeverity()));
        canonical.setLikelihood(riskLevel(canonical.getLikelihood(),duplicate.getLikelihood()));
        canonical.setPriority(new AdversarialIntegrityService().derivePriority(canonical.getSeverity(),canonical.getLikelihood()));
        duplicate.setMergedIntoFindingId(canonical.getId());
        findings.saveAll(List.of(canonical,duplicate));
    }
    private List<String> union(List<String> left,List<String> right){List<String> result=new ArrayList<>(left);result.addAll(right);return result.stream().distinct().toList();}
    private String riskLevel(String left,String right){return List.of("LOW","MEDIUM","HIGH").indexOf(left)>=List.of("LOW","MEDIUM","HIGH").indexOf(right)?left:right;}

    private List<String> strings(String json) {
        try { var root=mapper.readTree(json); List<String> out=new ArrayList<>(); if(root!=null && root.isArray()) root.forEach(item->out.add(item.isTextual()?item.asString():item.toString())); return out; }
        catch(JacksonException e) { return List.of(); }
    }
    private String json(Object value) { try{return mapper.writeValueAsString(value);}catch(JacksonException e){throw new IllegalStateException(e);} }
}
