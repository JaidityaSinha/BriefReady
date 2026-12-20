from pydantic import BaseModel
from typing import List, Literal
class Evidence(BaseModel):
    model_config = {"extra": "forbid"}
    text: str
class Requirement(BaseModel):
    model_config = {"extra": "forbid"}
    tempId: str
    title: str
    description: str
    classification: Literal["EXPLICIT", "INFERRED", "UNCLEAR"]
    evidence: List[Evidence]
    confidence: float
class Ambiguity(BaseModel):
    model_config = {"extra": "forbid"}
    tempId: str
    phrase: str
    issue: str
    question: str
class MissingDecision(BaseModel):
    model_config = {"extra": "forbid"}
    tempId: str
    topic: str
    question: str
class Deliverable(BaseModel):
    model_config = {"extra": "forbid"}
    tempId: str
    title: str
    description: str
    basedOn: List[str]
class Relationship(BaseModel):
    model_config = {"extra": "forbid"}
    sourceTempId: str
    targetTempId: str
    type: Literal[
    "EXTRACTED_FROM",
    "CLARIFIED_BY",
    "DERIVED_FROM",
    "DEPENDS_ON",
    "CONFLICTS_WITH",
    "SUPERSEDES"
    ]
    reason: str
class AnalysisResponse(BaseModel):
    model_config = {"extra": "forbid"}
    projectOverview: str
    requirements: List[Requirement]
    ambiguities: List[Ambiguity]
    missingDecisions: List[MissingDecision]
    conflicts: List[str]
    suggestedDeliverables: List[Deliverable]
    suggestedRelationships: List[Relationship]
class ScopeDriftChange(BaseModel):
    model_config = {"extra": "forbid"}
    tempId: str
    title: str
    changeType: Literal["NEW", "MODIFIED", "CONFLICTING", "REMOVED"]
    description: str
    affectedRequirementIds: List[str]
    impact: Literal["LOW", "MEDIUM", "HIGH"]
    reason: str
    evidence: List[Evidence]
class ScopeDriftResponse(BaseModel):
    model_config = {"extra": "forbid"}
    changes: List[ScopeDriftChange]
