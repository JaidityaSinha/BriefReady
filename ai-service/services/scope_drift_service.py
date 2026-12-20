
import json
from models.analysis_schema import ScopeDriftResponse
from services.groq_service import client, MODEL_NAME
from services.evidence_utils import add_scope_change_evidence_offsets

def analyze_scope_drift(approved_brief, new_client_request):
    prompt = f"""
    You are an expert project scope analyst.

    APPROVED PROJECT BRIEF:
    {json.dumps(approved_brief)}

    NEW CLIENT REQUEST:
    {new_client_request}

    Rules:
    1. Identify NEW requirements that are not present in the approved brief.
    2. Identify MODIFIED requirements when existing functionality or scope changes.
    3. Identify CONFLICTING requirements when a new request directly contradicts an approved requirement.
    4. Identify REMOVED requirements only when the client explicitly asks to remove existing functionality without specifying a replacement.
    5. When a client removes an existing feature and replaces it with an incompatible alternative, classify it as CONFLICTING rather than REMOVED.
    6. Do not treat additional details as conflicts unless they genuinely contradict an approved requirement.
    7. Do not invent changes or assume that a feature has been removed.
    8. Use only these change types: NEW, MODIFIED, CONFLICTING, REMOVED.
    9. Assign impact as LOW, MEDIUM or HIGH based on the likely effect on project scope, cost, time and complexity.
    10. For every change related to an existing requirement, include its exact ID in affectedRequirementIds.
    11. Copy requirement IDs exactly as they appear in approvedBrief.
    12. Never invent, modify or guess requirement IDs.
    13. For completely new functionality with no related existing requirement, return an empty affectedRequirementIds array.
    14. If a new request extends an existing requirement, classify it as MODIFIED when appropriate and include the existing requirement ID.
    15. If a new request contradicts an existing requirement, classify it as CONFLICTING and include the affected requirement ID.
    16. If an existing requirement is explicitly removed without replacement, classify it as REMOVED and include its ID.
    17. Provide a clear title for every detected change.
    18. Describe exactly what changed in the description field.
    19. Explain the classification in the reason field.
    20. Keep descriptions concise and understandable to clients.
    21. Do not treat any detected change as automatically approved.
    22. All changes must be presented for human review.
    23. For each change, include one or more exact, contiguous quotes from the NEW CLIENT REQUEST that directly support it.
    24. Evidence text must be copied verbatim; never paraphrase, combine separate spans, or include offsets.
    25. Return an empty changes array if no changes are detected.
    26. Return valid JSON matching the required schema.
    """

    response = client.chat.completions.create(
        model=MODEL_NAME,
        messages=[
            {
                "role": "user",
                "content": prompt
            }
        ],
        temperature=0,
        response_format={
            "type": "json_schema",
            "json_schema": {
                "name": "scope_drift_analysis",
                "strict": True,
                "schema": ScopeDriftResponse.model_json_schema()
            }
        }
    )

    result = json.loads(response.choices[0].message.content)

    # Generate temporary IDs for changes
    number = 1

    for change in result["changes"]:
        change["tempId"] = "SD" + str(number)
        number += 1
    add_scope_change_evidence_offsets(result["changes"], new_client_request)

    # Collect valid requirement IDs from the approved brief
    valid_ids = []

    requirements = approved_brief.get("requirements", [])

    for requirement in requirements:
        requirement_id = requirement.get("id")

        if requirement_id:
            valid_ids.append(requirement_id)
    # Remove invalid or duplicate requirement references
    for change in result["changes"]:
        checked_ids = []
        for requirement_id in change["affectedRequirementIds"]:
            if requirement_id in valid_ids:
                if requirement_id not in checked_ids:
                    checked_ids.append(requirement_id)
        change["affectedRequirementIds"] = checked_ids
    return result
