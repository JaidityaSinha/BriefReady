
from fastapi import APIRouter, HTTPException
from pydantic import BaseModel
from services.requirement_service import analyze_with_ai
router = APIRouter()
class ProjectRequest(BaseModel):
    projectRequest: str
@router.post("/api/v1/analyze")
def analyze_project(data: ProjectRequest):
    project_request = data.projectRequest
    if project_request.strip() == "":
        raise HTTPException(
            status_code=400,
            detail={
                "error": "INVALID_REQUEST",
                "message": "projectRequest must not be empty."
            }
        )
    try:
        result = analyze_with_ai(project_request)
        return result
    except Exception as error:
        print("AI Analysis Error:", error)
        raise HTTPException(
            status_code=500,
            detail={
                "error": "ANALYSIS_FAILED",
                "message": "Unable to analyze the project request."
            }
        )
