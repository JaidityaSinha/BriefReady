from pydantic import BaseModel, Field
from typing import List, Literal


class Evidence(BaseModel):
    model_config = {"extra": "forbid"}
    text: str


class Requirement(BaseModel):
    model_config = {"extra": "forbid"}
    title: str
    description: str
    classification: Literal["EXPLICIT", "INFERRED", "UNCLEAR"]
    evidence: List[Evidence]
    confidence: float


class Ambiguity(BaseModel):
    model_config = {"extra": "forbid"}
    phrase: str
    issue: str
    question: str


class MissingDecision(BaseModel):
    model_config = {"extra": "forbid"}
    topic: str
    question: str


class Deliverable(BaseModel):
    model_config = {"extra": "forbid"}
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
    projectTitle: str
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
    changeType: Literal["NEW", "MODIFIED", "CONFLICTING", "REMOVED", "NEEDS_CLARIFICATION"]
    description: str
    affectedRequirementIds: List[str]
    impact: Literal["LOW", "MEDIUM", "HIGH"]
    reason: str
    confidence: float = Field(ge=0.0, le=1.0)
    evidence: List[Evidence]


class ScopeDriftExtraction(BaseModel):
    model_config = {"extra": "forbid"}
    title: str
    description: str
    evidence: List[Evidence]


class ScopeDriftExtractionResponse(BaseModel):
    model_config = {"extra": "forbid"}
    changes: List[ScopeDriftExtraction]


class ScopeDriftResponse(BaseModel):
    model_config = {"extra": "forbid"}
    changes: List[ScopeDriftChange]


class AdversarialFinding(BaseModel):
    model_config = {"extra": "forbid"}
    tempId: str
    analyst: Literal["EDGE_CASE", "SECURITY", "FAILURE", "FEASIBILITY"]
    title: str
    failureScenario: str
    affectedRequirementIds: List[str]
    evidence: List[str]
    severity: Literal["LOW", "MEDIUM", "HIGH"]
    likelihood: Literal["LOW", "MEDIUM", "HIGH"]
    confidence: float = Field(ge=0.0, le=1.0)
    priority: Literal["LOW", "MEDIUM", "HIGH", "CRITICAL"]
    riskBasis: Literal["CONFIRMED", "CONDITIONAL", "UNSPECIFIED"]
    assumptions: List[str]
    openQuestions: List[str]
    suggestedMitigation: str
    status: Literal["OPEN"]


class AdversarialBriefResponse(BaseModel):
    model_config = {"extra": "forbid"}
    findings: List[AdversarialFinding]
