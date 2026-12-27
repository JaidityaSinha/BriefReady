
import json
from models.analysis_schema import (
    ScopeDriftExtractionResponse,
    ScopeDriftResponse,
)
from services.groq_service import (
    MAX_COMPLETION_TOKENS,
    MODEL_NAME,
    client,
)
from services.evidence_utils import add_scope_change_evidence_offsets
from services.scope_drift_matching import retrieve_requirement_candidates


def _chat_json(name, schema, prompt):
    response = client.chat.completions.create(
        model=MODEL_NAME,
        messages=[{"role": "user", "content": prompt}],
        temperature=0,
        max_completion_tokens=MAX_COMPLETION_TOKENS,
        response_format={
            "type": "json_schema",
            "json_schema": {
                "name": name,
                "strict": True,
                "schema": schema.model_json_schema(),
            },
        },
    )
    return json.loads(response.choices[0].message.content)


def _extract_changes(new_client_request):
    prompt = f"""
    Extract the distinct requested scope changes from the client's new request.
    This is an extraction step only. Do not compare with the approved brief and
    do not classify changes. Preserve separate requested outcomes when a request
    splits a broad capability into multiple requirements. Do not infer removal
    from an omitted feature. Every evidence item must be a short, exact,
    contiguous quote from the request. Return an empty changes array when the
    request contains no change.

    NEW CLIENT REQUEST:
    {new_client_request}
    """
    result = _chat_json(
        "scope_drift_extraction", ScopeDriftExtractionResponse, prompt
    )
    changes = result["changes"]
    for index, change in enumerate(changes, start=1):
        change["tempId"] = f"SD{index}"
    return changes


def _classification_prompt(approved_brief, extracted_changes, candidates_by_temp_id):
    candidate_context = []
    for change in extracted_changes:
        candidate_context.append({
            "tempId": change["tempId"],
            "title": change["title"],
            "description": change["description"],
            "evidence": change["evidence"],
            "candidateRequirements": candidates_by_temp_id[change["tempId"]],
        })
    return f"""
    You are an expert project scope analyst. Classify the extracted incoming
    changes against the latest accepted, active brief content below. Candidate
    requirements were retrieved using semantic embeddings; compare their actual
    wording and meaning before selecting IDs. The complete approved baseline is
    included so you can check explicit identity and context.

    APPROVED PROJECT BRIEF:
    {json.dumps(approved_brief, ensure_ascii=False)}

    INCOMING CHANGES AND RETRIEVED MATCH CANDIDATES:
    {json.dumps(candidate_context, ensure_ascii=False)}

    Classifications:
    - NEW: no meaningful match exists in the accepted brief.
    - MODIFIED: an existing requirement is replaced, refined, split, merged, or
      materially changed. A clear replacement is MODIFIED, including replacing
      Razorpay with Stripe.
    - REMOVED: the client explicitly withdraws an existing capability without a
      replacement. Silence or omission from this request is never evidence of
      removal.
    - CONFLICTING: incompatible requirements coexist and the client gives no
      clear replacement relationship.
    - NEEDS_CLARIFICATION: the wording or match is not reliable enough to
      determine one of the other classifications.

    Prefer one-to-one matches when unambiguous. Select multiple candidate IDs
    when one incoming change materially affects several accepted requirements.
    Several incoming changes may select the same accepted requirement when they
    collectively split or refine it. Do not use generic project requirements
    when a more specific candidate fits. An unrelated feature is NEW even when
    it belongs to the same project. Never invent IDs; only use IDs from the
    candidate requirements provided for that incoming change.

    Return one classified change for each extracted tempId, preserving its
    title, description, and exact evidence. Explain the relationship and why
    that classification fits. Assign impact LOW, MEDIUM, or HIGH. Set confidence
    from 0.0 to 1.0 to represent how strongly the supplied context supports the
    classification; it is not failure or change probability. Use
    NEEDS_CLARIFICATION when reliable classification is not possible. Return an
    empty changes array if extraction was empty. Do not approve or reject any
    change.
    """


def analyze_scope_drift(approved_brief, new_client_request, embedding_model=None):
    requirements = approved_brief.get("requirements", [])
    extracted_changes = _extract_changes(new_client_request)
    if not extracted_changes:
        return {"changes": []}

    candidate_lists = retrieve_requirement_candidates(
        extracted_changes, requirements, model=embedding_model
    )
    candidates_by_temp_id = {
        change["tempId"]: candidates
        for change, candidates in zip(extracted_changes, candidate_lists)
    }
    candidate_ids_by_temp_id = {
        temp_id: {str(candidate.get("id")) for candidate in candidates}
        for temp_id, candidates in candidates_by_temp_id.items()
    }
    classified = _chat_json(
        "scope_drift_analysis",
        ScopeDriftResponse,
        _classification_prompt(approved_brief, extracted_changes, candidates_by_temp_id),
    )["changes"]

    extracted_by_id = {change["tempId"]: change for change in extracted_changes}
    classified_ids = [change.get("tempId") for change in classified]
    if (len(classified_ids) != len(set(classified_ids))
            or set(classified_ids) != set(extracted_by_id)):
        raise ValueError("Classifier did not return exactly one result per extracted change")
    valid_changes = []
    for change in classified:
        source = extracted_by_id.get(change.get("tempId"))
        if source is None:
            continue
        valid_ids = []
        for requirement_id in change.get("affectedRequirementIds", []):
            if requirement_id not in candidate_ids_by_temp_id[change["tempId"]]:
                raise ValueError("Classifier returned a requirement outside its candidate set")
            if requirement_id not in valid_ids:
                valid_ids.append(requirement_id)
        if change["changeType"] != "NEW" and not valid_ids:
            raise ValueError("Classified existing-scope change has no requirement match")
        if change["changeType"] == "NEW" and valid_ids:
            raise ValueError("New change must not reference an existing requirement")
        change["affectedRequirementIds"] = valid_ids
        change["title"] = source["title"]
        change["description"] = source["description"]
        change["evidence"] = source["evidence"]
        valid_changes.append(change)

    result = {"changes": valid_changes}
    add_scope_change_evidence_offsets(result["changes"], new_client_request)
    return result
