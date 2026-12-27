package com.briefready.backend.service;

import com.briefready.backend.dto.response.AdversarialGraphResponseDTO;
import com.briefready.backend.entity.AdversarialFinding;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.util.*;

@Service
public class AdversarialGraphService {
    private final AdversarialRunRepository runs;
    private final AdversarialFindingRepository findings;
    private final AdversarialFindingRelationshipRepository relationships;
    private final ObjectMapper mapper;
    public AdversarialGraphService(AdversarialRunRepository runs, AdversarialFindingRepository findings,
            AdversarialFindingRelationshipRepository relationships,ObjectMapper mapper){
        this.runs=runs;this.findings=findings;this.relationships=relationships;this.mapper=mapper;
    }
    @Transactional(readOnly=true)
    @SuppressWarnings("unchecked")
    public AdversarialGraphResponseDTO get(UUID projectId,UUID runId){
        var run=runs.findByIdAndProjectId(runId,projectId).orElseThrow(()->new ResourceNotFoundException("Adversarial run was not found"));
        List<AdversarialGraphResponseDTO.Node> nodes=new ArrayList<>();
        List<AdversarialGraphResponseDTO.Edge> edges=new ArrayList<>();
        Map<String,Map<String,Object>> requirements=new HashMap<>();
        try { Map<String,Object> snapshot=mapper.readValue(run.getContextSnapshot(),Map.class); Object raw=snapshot.get("requirements");
            if(raw instanceof List<?> list) for(Object item:list) if(item instanceof Map<?,?> req && req.get("id")!=null) requirements.put(req.get("id").toString(),(Map<String,Object>)req);
        } catch(JacksonException e){throw new IllegalStateException("Stored context snapshot is invalid",e);}
        List<AdversarialFinding> runFindings=findings.findByRunIdAndMergedIntoFindingIdIsNullOrderByCreatedAtAsc(runId);
        for(AdversarialFinding finding:runFindings){
            String fid="finding:"+finding.getId(); List<String> analysts=readList(finding.getAnalysts());
            Map<String,Object> data=new LinkedHashMap<>(); data.put("severity",finding.getSeverity()); data.put("likelihood",finding.getLikelihood());
            data.put("confidence",finding.getConfidence()); data.put("priority",finding.getPriority()); data.put("reviewStatus",finding.getReviewStatus().name());
            data.put("reasoning",finding.getFailureScenario()); data.put("analysts",analysts); data.put("riskBasis",finding.getRiskBasis());
            data.put("resolution",finding.getResolution()); data.put("originalOutputs",readList(finding.getOriginalOutput()));
            nodes.add(new AdversarialGraphResponseDTO.Node(fid,"FINDING",finding.getTitle(),data));
            for(String analyst:analysts){String aid="analyst:"+analyst; nodes.add(new AdversarialGraphResponseDTO.Node(aid,"ANALYST",analyst,Map.of("analyst",analyst)));
                edges.add(edge("analyst-"+analyst+"-"+finding.getId(),aid,fid,"IDENTIFIED_BY",null));}
            for(String requirementId:readList(finding.getAffectedRequirementIds())){Map<String,Object> requirement=requirements.get(requirementId); if(requirement==null) continue;
                String rid="requirement:"+requirementId; String label=Objects.toString(requirement.getOrDefault("title","Requirement"));
                nodes.add(new AdversarialGraphResponseDTO.Node(rid,"REQUIREMENT",label,Map.of("requirementId",requirementId,"description",Objects.toString(requirement.get("description"),""))));
                edges.add(edge("affects-"+requirementId+"-"+finding.getId(),rid,fid,"AFFECTS",null));}
            List<String> evidence=readList(finding.getEvidence()); for(int index=0;index<evidence.size();index++){String eid="evidence:"+finding.getId()+":"+index;
                nodes.add(new AdversarialGraphResponseDTO.Node(eid,"EVIDENCE",evidence.get(index),Map.of("origin","SOURCE_EVIDENCE","excerpt",evidence.get(index))));
                edges.add(edge("supported-"+finding.getId()+"-"+index,fid,eid,"SUPPORTED_BY",null));}
            if(finding.getSuggestedMitigation()!=null&&!finding.getSuggestedMitigation().isBlank()){String mid="mitigation:"+finding.getId();
                nodes.add(new AdversarialGraphResponseDTO.Node(mid,"MITIGATION",finding.getSuggestedMitigation(),Map.of("humanApproved",finding.getReviewStatus().name().equals("ADDRESSED"))));
                edges.add(edge("mitigated-"+finding.getId(),fid,mid,"MITIGATED_BY",null));}
        }
        Map<String,AdversarialGraphResponseDTO.Node> unique=new LinkedHashMap<>(); nodes.forEach(node->unique.putIfAbsent(node.id(),node));
        relationships.findBySourceFindingRunIdOrTargetFindingRunId(runId,runId).stream()
                .filter(item->"RELATED".equals(item.getRelationshipType()))
                .forEach(item->edges.add(edge("related-"+item.getId(),"finding:"+item.getSourceFinding().getId(),
                        "finding:"+item.getTargetFinding().getId(),"RELATED_TO",item.getReason())));
        return new AdversarialGraphResponseDTO(projectId.toString(),runId.toString(),List.copyOf(unique.values()),edges);
    }
    private AdversarialGraphResponseDTO.Edge edge(String id,String source,String target,String type,String reason){return new AdversarialGraphResponseDTO.Edge(id,source,target,type,reason);}
    private List<String> readList(String value){try{var root=mapper.readTree(value);List<String> result=new ArrayList<>();if(root!=null&&root.isArray())root.forEach(item->result.add(item.isTextual()?item.asString():item.toString()));return result;}catch(JacksonException e){return List.of();}}
}
