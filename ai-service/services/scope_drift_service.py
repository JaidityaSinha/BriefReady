
import json
from models.analysis_schema import ScopeDriftResponse
from services.groq_service import (
    MAX_COMPLETION_TOKENS,
    MODEL_NAME,
    client,
)
from services.evidence_utils import add_scope_change_evidence_offsets

def analyze_scope_drift(approved_brief, new_client_request):
    prompt = f"""
    You are an expert project scope analyst.

    APPROVED PROJECT BRIEF:
    {json.dumps(approved_brief)}

    NEW CLIENT REQUEST:
    {new_client_request}

    Classification rules:
    - NEW: Use when the request adds genuinely new functionality or capability
      that is not covered by an approved requirement. Do not call it MODIFIED
      just because it belongs to the same website, product, or project.
    - MODIFIED: Use only when an existing requirement is extended, refined, or
      adjusted compatibly, without reversing or prohibiting behavior it
      explicitly requires.
    - CONFLICTING: Use when the request explicitly reverses, prohibits,
      removes, or contradicts behavior required by an approved requirement.
      Prefer CONFLICTING over MODIFIED for these explicit contradictions. In
      reason, name the approved behavior and explain exactly how the new
      request opposes it.
    - REMOVED: Use when the client explicitly asks to remove an entire existing
      capability without specifying a replacement. Do not use REMOVED when the
      request replaces or narrows a specifically approved behavior in a
      contradictory way.

    Examples (illustrative; classify the actual request against the approved
    brief):
    - An approved online store adds product comparison functionality:
      NEW, because comparison is a new capability even though it is part of
      the same store.
    - An approved requirement supports Razorpay and cash on delivery; the
      client adds Stripe alongside both methods: MODIFIED, because the new
      method is compatible with the approved options.
    - The same approved payment requirement is changed to remove Razorpay and
      support cash on delivery only: CONFLICTING, because the request removes
      an explicitly approved payment option.
    - An approved requirement requires authentication before checkout; the
      client asks to allow checkout without authentication: CONFLICTING,
      because the request reverses the authentication requirement.
    - An approved customer storefront adds an unrelated admin inventory export:
      NEW, not MODIFIED, because sharing a project does not make the feature
      part of an existing requirement.

    Match each change to the most specific relevant approved requirement.
    Do not match against a generic requirement such as "Create a website" when
    a more specific requirement describes the affected behavior.
    Do not treat compatible added detail as a conflict. Do not invent changes
    or assume a feature has been removed.
    Use only these change types: NEW, MODIFIED, CONFLICTING, REMOVED.
    Assign impact as LOW, MEDIUM or HIGH based on the likely effect on project
    scope, cost, time and complexity.
    For every change related to an existing requirement, include its exact ID
    in affectedRequirementIds. Copy requirement IDs exactly as they appear in
    approvedBrief; never invent, modify or guess IDs. For completely new
    functionality with no related existing requirement, return an empty
    affectedRequirementIds array.
    Provide a clear title, describe exactly what changed, and explain the
    classification in reason. Keep descriptions concise and understandable
    to clients. Do not treat any detected change as automatically approved;
    all changes must be presented for human review.
    For each change, include one or more exact, contiguous quotes from the NEW
    CLIENT REQUEST that directly support it. Evidence text must be copied
    verbatim; never paraphrase, combine separate spans, or include offsets.
    Return an empty changes array if no changes are detected. Return valid JSON
    matching the required schema.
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
        max_completion_tokens=MAX_COMPLETION_TOKENS,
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
