package com.briefready.backend.dto.response;
import java.util.List;
import java.util.Map;
public record AdversarialGraphResponseDTO(String projectId, String runId,
        List<Node> nodes, List<Edge> edges) {
    public record Node(String id, String type, String label, Map<String,Object> data) {}
    public record Edge(String id, String source, String target, String relationshipType, String reason) {}
}
