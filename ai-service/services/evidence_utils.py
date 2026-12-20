def add_scope_change_evidence_offsets(changes, new_client_request):
    for change in changes:
        evidence = change.get("evidence")
        if not evidence:
            raise ValueError("Scope Drift changes must include evidence.")

        for item in evidence:
            text = item.get("text")
            if not isinstance(text, str) or not text:
                raise ValueError("Scope Drift evidence text must not be empty.")
            start_offset = new_client_request.find(text)
            if start_offset < 0:
                raise ValueError(
                    "Scope Drift evidence is not an exact substring "
                    "of the new client request."
                )
            item["startOffset"] = start_offset
            item["endOffset"] = start_offset + len(text)

    return changes
