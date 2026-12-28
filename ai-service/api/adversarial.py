from typing import Any, Dict

from fastapi import APIRouter, HTTPException
from pydantic import BaseModel

from services.adversarial_service import (
    InvalidAdversarialResponseError,
    analyze_adversarial_brief,
    correlate_adversarial_findings,
)

router = APIRouter()


class AdversarialBriefRequest(BaseModel):
    brief: Dict[str, Any]
    analyst: str | None = None


class AdversarialCorrelationRequest(BaseModel):
    findings: list[Dict[str, Any]]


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
        analyst = data.analyst

        if analyst is not None and analyst not in {
            "EDGE_CASE", "SECURITY", "FAILURE", "FEASIBILITY"
        }:
            raise ValueError("Unsupported analyst perspective.")

        return analyze_adversarial_brief(
            data.brief,
            analyst=analyst,
        )

    except InvalidAdversarialResponseError as error:
        raise HTTPException(
            status_code=502,
            detail={"error": "INVALID_AI_RESPONSE", "message": "The adversarial AI analysis returned an invalid response."},
        ) from error

    except ValueError as error:
        raise HTTPException(
            status_code=400,
            detail={"error": "INVALID_REQUEST", "message": str(error)},
        ) from error

    except Exception as error:
        print("Adversarial Analysis Error:", repr(error))
        raise HTTPException(
            status_code=502,
            detail={
                "error": "ANALYSIS_FAILED",
                "message": "The adversarial AI analysis failed.",
            },
        ) from error


@router.post("/api/v1/adversarial/correlate")
def correlate(data: AdversarialCorrelationRequest):
    try:
        return correlate_adversarial_findings(data.findings)

    except ValueError as error:
        raise HTTPException(
            status_code=400,
            detail={"error": "INVALID_REQUEST", "message": str(error)},
        ) from error

    except Exception as error:
        print("Adversarial Correlation Error:", repr(error))
        raise HTTPException(
            status_code=502,
            detail={
                "error": "CORRELATION_FAILED",
                "message": "Unable to correlate findings.",
            },
        ) from error