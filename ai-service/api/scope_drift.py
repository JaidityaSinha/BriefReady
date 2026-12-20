
from fastapi import APIRouter, HTTPException
from pydantic import BaseModel
from typing import Dict, Any
from services.scope_drift_service import analyze_scope_drift
router = APIRouter()
class ScopeDriftRequest(BaseModel):
    approvedBrief: Dict[str, Any]
    newClientRequest: str
@router.post("/api/v1/scope-drift/analyze")
def analyze_scope(data: ScopeDriftRequest):

    if not data.approvedBrief:
        raise HTTPException(
            status_code=400,
            detail={
                "error": "INVALID_REQUEST",
                "message": "approvedBrief must not be empty."
            }
        )
    if data.newClientRequest.strip() == "":
        raise HTTPException(
            status_code=400,
            detail={
                "error": "INVALID_REQUEST",
                "message": "newClientRequest must not be empty."
            }
        )
    try:
        result = analyze_scope_drift(
            data.approvedBrief,
            data.newClientRequest
        )
        return result
    except Exception as error:
        print("Scope Drift Error:", error)
        raise HTTPException(
            status_code=500,
            detail={
                "error": "ANALYSIS_FAILED",
                "message": "Unable to analyze scope changes."
            }
        )