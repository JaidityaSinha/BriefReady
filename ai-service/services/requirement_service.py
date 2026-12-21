import json
from models.analysis_schema import AnalysisResponse
from services.groq_service import (
    MAX_COMPLETION_TOKENS,
    MODEL_NAME,
    client,
)

def create_evidence(evidence_text, project_request, number):
    start = project_request.find(evidence_text)
    if start == -1:
        return None
    end = start + len(evidence_text)
    return {
        "tempId": "E" + str(number),
        "text": evidence_text,
        "startOffset": start,
        "endOffset": end
    }

def analyze_with_ai(project_request):
    prompt = f"""
    You are an expert project requirement analyst.
    Analyze this client request:
    {project_request}

    Rules:
    1. Identify explicit requirements directly stated by the client.
    2. Identify inferred requirements separately.
    3. Never present inferred requirements as confirmed.
    4. Identify unclear statements and classify them as UNCLEAR.
    5. Evidence must be an exact quotation from the original request.
    6. Provide the shortest exact phrase that supports each requirement.
    7. Never use the entire sentence if a shorter phrase is sufficient.
    8. For inferred requirements, provide evidence only when the original text genuinely supports the inference.
    9. Never invent, paraphrase or modify evidence.
    10. Do not generate temporary IDs or character offsets. Python generates them.
    11. Identify ambiguities and explain why each phrase is unclear.
    12. Identify missing decisions requiring client clarification.
    13. Detect conflicts only when requirements genuinely contradict each other.
    14. Suggest relevant and realistic project deliverables.
    15. Do not invent client decisions, technologies, payment gateways or implementation choices.
    16. Keep inferred requirements conservative and relevant.
    17. Return empty arrays when no items are found.
    18. Return all field names exactly as defined in the required JSON schema.
    19. Return valid JSON matching the required schema.
    20. In basedOn, provide requirement IDs or exact requirement titles.
    """
    response = client.chat.completions.create(
        model=MODEL_NAME,
        messages=[{"role": "user", "content": prompt}],
        temperature=0,
        max_completion_tokens=MAX_COMPLETION_TOKENS,
        response_format={
            "type": "json_schema",
            "json_schema": {
                "name": "briefready_analysis",
                "strict": True,
                "schema": AnalysisResponse.model_json_schema()
            }
        }
    )
    result = json.loads(response.choices[0].message.content)
    evidence_number = 1
    requirement_number = 1
    for requirement in result["requirements"]:
        requirement["tempId"] = "R" + str(requirement_number)
        requirement_number += 1
        valid_evidence = []
        for evidence in requirement["evidence"]:
            new_evidence = create_evidence(evidence["text"], project_request, evidence_number)
            if new_evidence is not None:
                valid_evidence.append(new_evidence)
                evidence_number += 1
        requirement["evidence"] = valid_evidence
    number = 1
    for item in result["ambiguities"]:
        item["tempId"] = "A" + str(number)
        number += 1
    number = 1
    for item in result["missingDecisions"]:
        item["tempId"] = "M" + str(number)
        number += 1
    number = 1
    for item in result["suggestedDeliverables"]:
        item["tempId"] = "D" + str(number)
        number += 1
    requirement_title_to_id = {}
    valid_requirement_ids = []
    for requirement in result["requirements"]:
        title = requirement["title"].strip().lower()
        requirement_id = requirement["tempId"]
        requirement_title_to_id[title] = requirement_id
        valid_requirement_ids.append(requirement_id)
    for deliverable in result["suggestedDeliverables"]:
        valid_ids = []
        for reference in deliverable["basedOn"]:
            reference_text = str(reference).strip()
            if reference_text in valid_requirement_ids:
                requirement_id = reference_text
            else:
                requirement_id = requirement_title_to_id.get(reference_text.lower())
            if requirement_id is not None and requirement_id not in valid_ids:
                valid_ids.append(requirement_id)
        deliverable["basedOn"] = valid_ids
    relationships = []
    for requirement in result["requirements"]:
        for evidence in requirement["evidence"]:
            relationship_type = "EXTRACTED_FROM"
            relationships.append({
                "sourceTempId": requirement["tempId"],
                "targetTempId": evidence["tempId"],
                "type": relationship_type,
                "reason": "Requirement is supported by this exact passage."
            })
    result["suggestedRelationships"] = relationships
    return result
