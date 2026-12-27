from typing import Any, Dict

from fastapi import APIRouter, HTTPException
from pydantic import BaseModel

from services.adversarial_service import analyze_adversarial_brief

router = APIRouter()


class AdversarialBriefRequest(BaseModel):
    brief: Dict[str, Any]


@router.post("/api/v1/adversarial/analyze")
def analyze_adversarial(data: AdversarialBriefRequest):
    if not data.brief:
        raise HTTPException(
            status_code=400,
            detail={
                "error": "INVALID_REQUEST",
                "message": "brief must not be empty.",
            },
        )
    try:
        return analyze_adversarial_brief(data.brief)
    except ValueError as error:
        raise HTTPException(
            status_code=400,
            detail={"error": "INVALID_REQUEST", "message": str(error)},
        ) from error
    except Exception as error:
        print("Adversarial Analysis Error:", error)
        raise HTTPException(
            status_code=500,
            detail={
                "error": "ANALYSIS_FAILED",
                "message": "Unable to analyze the project brief.",
            },
        ) from error
