import {
    useEffect,
    useMemo,
    useState,
    type DragEvent,
    type FormEvent,
} from "react";
import {
    AlertCircle,
    Check,
    ChevronDown,
    ChevronUp,
    Clipboard,
    FilePlus2,
    GripVertical,
    LoaderCircle,
    Pencil,
    Save,
    Trash2,
    X,
} from "lucide-react";
import { Link, useSearchParams } from "react-router-dom";
import HoldToConfirmButton from "../components/ui/HoldToConfirmButton";
import Magnetic from "../components/ui/Magnetic";
import ProjectSelector from "../components/ui/ProjectSelector";
import Skeleton from "../components/ui/Skeleton";
import {
    answerClarification,
    createAnalysis,
    createRequirement,
    deleteProject,
    deleteRequirement,
    getApiErrorMessage,
    getProject,
    getProjectClarifications,
    getProjectEvidence,
    getProjectRequirements,
    getProjectScopeChanges,
    getProjectVersion,
    getProjectVersions,
    getProjects,
    resolveClarification,
    reviewRequirement,
    reviewRemovalProposal,
    updateRequirement,
} from "../services/projectApi";
import type {
    BriefSnapshot,
    BriefVersionSummary,
    ClarificationResponse,
    EvidenceResponse,
    ProjectSummary,
    RequirementResponse,
    ScopeChangeResponse,
} from "../types/api";
import { shortProjectTitle } from "../utils/projectTitle";
import "./ProjectBriefPage.css";

interface BriefData {
    project: ProjectSummary;
    requirements: RequirementResponse[];
    scopeChanges: ScopeChangeResponse[];
    clarifications: ClarificationResponse[];
    evidence: EvidenceResponse[];
    versions: BriefVersionSummary[];
    snapshot: BriefSnapshot | null;
}

const EMPTY_PROJECTS: ProjectSummary[] = [];
const EMPTY_REQUIREMENTS: RequirementResponse[] = [];
const EMPTY_CLARIFICATIONS: ClarificationResponse[] = [];
const REVIEW_CHECK_DURATION_MS = 420;
const REVIEW_COLLAPSE_DURATION_MS = 300;
const REVIEW_MOVE_DURATION_MS = 380;

function readRequirementOrder(projectId: string): string[] {
    try {
        const stored = window.localStorage.getItem(
            `briefready-requirement-order:${projectId}`,
        );
        if (!stored) return [];
        const parsed: unknown = JSON.parse(stored);
        return Array.isArray(parsed)
            ? parsed.filter((id): id is string => typeof id === "string")
            : [];
    } catch (error) {
        console.warn("Could not load the saved requirement order.", error);
        return [];
    }
}

function prepareReviewAudio(): AudioContext | null {
    if (!window.AudioContext) return null;
    try {
        const context = new window.AudioContext();
        void context.resume().catch((error: unknown) => {
            console.warn("Review sound could not be enabled.", error);
        });
        return context;
    } catch (error) {
        console.warn("Review sound is unavailable.", error);
        return null;
    }
}

function playApprovalChime(context: AudioContext) {
    try {
        const now = context.currentTime;
        const notes = [
            { frequency: 660, startAt: now },
            { frequency: 880, startAt: now + 0.12 },
        ];

        notes.forEach(({ frequency, startAt }, index) => {
            const oscillator = context.createOscillator();
            const volume = context.createGain();
            oscillator.type = "sine";
            oscillator.frequency.setValueAtTime(frequency, startAt);
            volume.gain.setValueAtTime(0.0001, startAt);
            volume.gain.exponentialRampToValueAtTime(0.045, startAt + 0.015);
            volume.gain.exponentialRampToValueAtTime(0.0001, startAt + 0.16);
            oscillator.connect(volume);
            volume.connect(context.destination);
            oscillator.start(startAt);
            oscillator.stop(startAt + 0.17);
            if (index === notes.length - 1) {
                oscillator.addEventListener("ended", () => {
                    void context.close().catch((error: unknown) => {
                        console.warn("Review sound could not be closed.", error);
                    });
                }, { once: true });
            }
        });
    } catch (error) {
        console.warn("Approval sound could not be played.", error);
        void context.close().catch((closeError: unknown) => {
            console.warn("Review sound could not be closed.", closeError);
        });
    }
}

function playRejectionCue(context: AudioContext) {
    try {
        const now = context.currentTime;
        const notes = [
            { frequency: 523, startAt: now },
            { frequency: 392, startAt: now + 0.14 },
        ];

        notes.forEach(({ frequency, startAt }, index) => {
            const oscillator = context.createOscillator();
            const volume = context.createGain();
            oscillator.type = "sine";
            oscillator.frequency.setValueAtTime(frequency, startAt);
            volume.gain.setValueAtTime(0.0001, startAt);
            volume.gain.exponentialRampToValueAtTime(0.032, startAt + 0.015);
            volume.gain.exponentialRampToValueAtTime(0.0001, startAt + 0.12);
            oscillator.connect(volume);
            volume.connect(context.destination);
            oscillator.start(startAt);
            oscillator.stop(startAt + 0.13);
            if (index === notes.length - 1) {
                oscillator.addEventListener("ended", () => {
                    void context.close().catch((error: unknown) => {
                        console.warn("Review sound could not be closed.", error);
                    });
                }, { once: true });
            }
        });
    } catch (error) {
        console.warn("Rejection sound could not be played.", error);
        void context.close().catch((closeError: unknown) => {
            console.warn("Review sound could not be closed.", closeError);
        });
    }
}

function closeReviewAudio(context: AudioContext | null) {
    if (!context || context.state === "closed") return;
    void context.close().catch((error: unknown) => {
        console.warn("Review sound could not be closed.", error);
    });
}

async function loadBriefData(projectId: string): Promise<BriefData> {
    const [project, requirements, clarifications, evidence, versions, scopeChanges] = await Promise.all([
        getProject(projectId),
        getProjectRequirements(projectId),
        getProjectClarifications(projectId),
        getProjectEvidence(projectId),
        getProjectVersions(projectId),
        getProjectScopeChanges(projectId),
    ]);
    const latestVersion = versions[0]
        ? await getProjectVersion(projectId, versions[0].versionNumber)
        : null;
    return {
        project,
        requirements,
        scopeChanges,
        clarifications,
        evidence,
        versions,
        snapshot: latestVersion?.snapshot ?? null,
    };
}

function ProjectBriefPage() {
    const [searchParams, setSearchParams] = useSearchParams();
    const projectId = searchParams.get("projectId") ?? "";
    const [projects, setProjects] = useState<ProjectSummary[]>(EMPTY_PROJECTS);
    const [projectsLoading, setProjectsLoading] = useState(true);
    const [data, setData] = useState<BriefData | null>(null);
    const [dataLoading, setDataLoading] = useState(true);
    const [requestText, setRequestText] = useState("");
    const [analyzing, setAnalyzing] = useState(false);
    const [deletingProject, setDeletingProject] = useState(false);
    const [savingId, setSavingId] = useState<string | null>(null);
    const [error, setError] = useState<string | null>(null);
    const [notice, setNotice] = useState<string | null>(null);
    const [copying, setCopying] = useState(false);
    const [editingId, setEditingId] = useState<string | null>(null);
    const [editTitle, setEditTitle] = useState("");
    const [editDescription, setEditDescription] = useState("");
    const [newRequirementOpen, setNewRequirementOpen] = useState(false);
    const [newTitle, setNewTitle] = useState("");
    const [newDescription, setNewDescription] = useState("");
    const [answers, setAnswers] = useState<Record<string, string>>({});
    const [requirementOrderState, setRequirementOrderState] = useState<{
        projectId: string;
        order: string[];
    } | null>(null);
    const [draggedRequirementId, setDraggedRequirementId] = useState<string | null>(null);
    const [dragOverRequirementId, setDragOverRequirementId] = useState<string | null>(null);
    const [reviewAnimation, setReviewAnimation] = useState<{
        id: string;
        phase: "check" | "collapse" | "moved";
        decision: "approve" | "reject";
    } | null>(null);

    useEffect(() => {
        if (!notice && !error) return;
        const timeout = window.setTimeout(() => {
            setNotice(null);
            setError(null);
        }, 1500);
        return () => window.clearTimeout(timeout);
    }, [notice, error]);

    useEffect(() => {
        let active = true;
        getProjects()
            .then((result) => {
                if (!active) return;
                setProjects(result);
                setDataLoading(result.length > 0);
                setSearchParams((current) => {
                    if (current.get("projectId") || !result[0]) return current;
                    const next = new URLSearchParams(current);
                    next.set("projectId", result[0].id);
                    return next;
                }, { replace: true });
            })
            .catch((loadError: unknown) => {
                if (active) {
                    setError(getApiErrorMessage(loadError));
                    setDataLoading(false);
                }
            })
            .finally(() => {
                if (active) setProjectsLoading(false);
            });
        return () => {
            active = false;
        };
    }, [setSearchParams]);

    useEffect(() => {
        if (!projectId) {
            return;
        }
        let active = true;
        loadBriefData(projectId)
            .then((result) => {
                if (active) setData(result);
            })
            .catch((loadError: unknown) => {
                if (active) setError(getApiErrorMessage(loadError));
            })
            .finally(() => {
                if (active) setDataLoading(false);
            });
        return () => {
            active = false;
        };
    }, [projectId]);

    const requirementOrder = useMemo(() => {
        if (requirementOrderState?.projectId === projectId) {
            return requirementOrderState.order;
        }
        return projectId ? readRequirementOrder(projectId) : [];
    }, [projectId, requirementOrderState]);
    const requirements = useMemo(() => {
        const activeRequirements = data?.requirements.filter((item) => item.active)
            ?? EMPTY_REQUIREMENTS;
        const order = new Map(requirementOrder.map((id, index) => [id, index]));
        return [...activeRequirements].sort((a, b) =>
            (order.get(a.id) ?? Number.MAX_SAFE_INTEGER)
            - (order.get(b.id) ?? Number.MAX_SAFE_INTEGER),
        );
    }, [data, requirementOrder]);
    const scopeChanges = data?.scopeChanges ?? [];
    const clarifications = data?.clarifications ?? EMPTY_CLARIFICATIONS;
    const explicitRequirements = useMemo(
        () => requirements.filter((item) => item.status === "CONFIRMED"),
        [requirements],
    );
    const inferred = useMemo(
        () => requirements.filter((item) => item.status === "INFERRED"),
        [requirements],
    );
    const unclear = useMemo(
        () => requirements.filter((item) => item.status === "UNCLEAR"),
        [requirements],
    );
    const requirementGroups = [
        { label: "Explicit in the request", items: explicitRequirements, classification: "CONFIRMED" },
        { label: "AI-inferred", items: inferred, classification: "INFERRED" },
        { label: "Unclear", items: unclear, classification: "UNCLEAR" },
    ];

    function selectProject(nextProjectId: string) {
        setData(null);
        setError(null);
        setNotice(null);
        setDataLoading(Boolean(nextProjectId));
        if (nextProjectId) {
            setSearchParams({ projectId: nextProjectId });
        } else {
            setSearchParams({});
        }
    }

    function moveRequirementWithinGroup(
        requirementId: string,
        targetIndex: number,
        groupItems: RequirementResponse[],
    ): boolean {
        const groupOrder = groupItems.map((item) => item.id);
        const sourceIndex = groupOrder.indexOf(requirementId);
        if (sourceIndex < 0 || groupOrder.length < 2) return true;

        const [movingId] = groupOrder.splice(sourceIndex, 1);
        const boundedIndex = Math.max(0, Math.min(targetIndex, groupOrder.length));
        groupOrder.splice(boundedIndex, 0, movingId);

        const groupIds = new Set(groupItems.map((item) => item.id));
        const nextOrder = requirements.map((item) => item.id);
        let nextGroupIndex = 0;
        for (let index = 0; index < nextOrder.length; index += 1) {
            if (groupIds.has(nextOrder[index])) {
                nextOrder[index] = groupOrder[nextGroupIndex];
                nextGroupIndex += 1;
            }
        }

        let persisted = true;
        try {
            window.localStorage.setItem(
                `briefready-requirement-order:${projectId}`,
                JSON.stringify(nextOrder),
            );
        } catch (storageError) {
            console.warn("Could not save the requirement order.", storageError);
            persisted = false;
        }
        setRequirementOrderState({ projectId, order: nextOrder });
        setNotice(persisted
            ? "Requirement order updated."
            : "Order changed, but could not be saved in this browser.");
        return persisted;
    }

    function handleRequirementDrop(
        event: DragEvent<HTMLElement>,
        target: RequirementResponse,
        groupItems: RequirementResponse[],
    ) {
        event.preventDefault();
        const sourceId = draggedRequirementId
            ?? event.dataTransfer.getData("text/plain");
        if (!sourceId || sourceId === target.id) return;

        const targetBounds = event.currentTarget.getBoundingClientRect();
        const droppedAfter = event.clientY > targetBounds.top + targetBounds.height / 2;
        const remaining = groupItems.filter((item) => item.id !== sourceId);
        const targetIndex = remaining.findIndex((item) => item.id === target.id);
        const insertionIndex = Math.max(
            0,
            Math.min(targetIndex + (droppedAfter ? 1 : 0), remaining.length),
        );
        moveRequirementWithinGroup(sourceId, insertionIndex, groupItems);
        setDraggedRequirementId(null);
        setDragOverRequirementId(null);
    }

    async function removeCurrentProject() {
        const projectName = data?.project.name
            ?? projects.find((project) => project.id === projectId)?.name;
        if (!projectId || !projectName) return;

        setDeletingProject(true);
        setError(null);
        try {
            await deleteProject(projectId);
            const remainingProjects = projects.filter(
                (project) => project.id !== projectId,
            );
            setProjects(remainingProjects);
            setData(null);
            setNotice("Project and its analysis were deleted.");

            if (remainingProjects[0]) {
                setDataLoading(true);
                setSearchParams({ projectId: remainingProjects[0].id });
            } else {
                setDataLoading(false);
                setSearchParams({});
            }
        } catch (deleteError: unknown) {
            setError(getApiErrorMessage(
                deleteError,
                "The project could not be deleted. Try again.",
            ));
        } finally {
            setDeletingProject(false);
        }
    }

    async function refreshProject(projectIdToRefresh = projectId) {
        if (!projectIdToRefresh) return;
        const refreshed = await loadBriefData(projectIdToRefresh);
        setData(refreshed);
        setProjects((current) => current.map((project) =>
            project.id === refreshed.project.id ? refreshed.project : project,
        ));
    }

    async function analyzeRequest(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        if (!requestText.trim()) return;

        setAnalyzing(true);
        setError(null);
        setNotice(null);
        try {
            const result = await createAnalysis(requestText.trim());
            setRequestText("");
            setNotice("Brief created. AI-generated requirements are pending your review.");
            setData(null);
            setDataLoading(true);
            setSearchParams({ projectId: result.projectId });
            getProjects()
                .then(setProjects)
                .catch((loadError: unknown) =>
                    setError(getApiErrorMessage(loadError)));
        } catch (analysisError: unknown) {
            setError(getApiErrorMessage(analysisError));
        } finally {
            setAnalyzing(false);
        }
    }

    async function saveRequirement(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        if (!projectId || !editingId) return;
        setSavingId(editingId);
        setError(null);
        try {
            await updateRequirement(
                projectId,
                editingId,
                editTitle.trim(),
                editDescription.trim(),
            );
            setEditingId(null);
            setNotice("Requirement updated and returned to pending review.");
            await refreshProject();
        } catch (saveError: unknown) {
            setError(getApiErrorMessage(saveError));
        } finally {
            setSavingId(null);
        }
    }

    async function addRequirement(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        if (!projectId || !newTitle.trim()) return;
        setSavingId("new-requirement");
        setError(null);
        try {
            await createRequirement(
                projectId,
                newTitle.trim(),
                newDescription.trim(),
            );
            setNewTitle("");
            setNewDescription("");
            setNewRequirementOpen(false);
            setNotice("Requirement added as an AI suggestion, pending approval.");
            await refreshProject();
        } catch (saveError: unknown) {
            setError(getApiErrorMessage(saveError));
        } finally {
            setSavingId(null);
        }
    }

    async function setRequirementApproval(
        requirement: RequirementResponse,
        decision: "approve" | "reject",
    ) {
        const reviewAudio = prepareReviewAudio();
        const groupItems = requirements.filter(
            (item) => item.status === requirement.status,
        );
        setSavingId(requirement.id);
        setError(null);
        try {
            await reviewRequirement(projectId, requirement.id, decision);
            if (reviewAudio) {
                if (decision === "approve") {
                    playApprovalChime(reviewAudio);
                } else {
                    playRejectionCue(reviewAudio);
                }
            }
            const reducedMotion = window.matchMedia(
                "(prefers-reduced-motion: reduce)",
            ).matches;
            if (!reducedMotion) {
                setReviewAnimation({ id: requirement.id, phase: "check", decision });
                await new Promise<void>((resolve) =>
                    window.setTimeout(resolve, REVIEW_CHECK_DURATION_MS));
                setReviewAnimation({ id: requirement.id, phase: "collapse", decision });
                await new Promise<void>((resolve) =>
                    window.setTimeout(resolve, REVIEW_COLLAPSE_DURATION_MS));
            }
            const orderPersisted = moveRequirementWithinGroup(
                requirement.id,
                groupItems.length - 1,
                groupItems,
            );
            if (!reducedMotion) {
                setReviewAnimation({ id: requirement.id, phase: "moved", decision });
            }
            setNotice(
                `${decision === "approve"
                    ? "Requirement approved."
                    : "Requirement rejected."}${orderPersisted
                    ? "" : " The updated order may not persist after refresh."}`,
            );
            await refreshProject();
            if (!reducedMotion) {
                window.setTimeout(
                    () => setReviewAnimation((current) =>
                        current?.id === requirement.id ? null : current),
                    REVIEW_MOVE_DURATION_MS,
                );
            }
        } catch (reviewError: unknown) {
            closeReviewAudio(reviewAudio);
            setReviewAnimation(null);
            setError(getApiErrorMessage(reviewError));
        } finally {
            setSavingId(null);
        }
    }

    async function setRemovalApproval(
        change: ScopeChangeResponse,
        decision: "approve" | "reject",
    ) {
        setSavingId(change.id);
        setError(null);
        try {
            await reviewRemovalProposal(projectId, change.id, decision);
            setNotice(decision === "approve"
                ? "Removal approved. The original requirement is now out of active scope."
                : "Removal rejected. The original requirement remains active.");
            await refreshProject();
        } catch (reviewError: unknown) {
            setError(getApiErrorMessage(reviewError));
        } finally {
            setSavingId(null);
        }
    }

    async function removeRequirement(requirement: RequirementResponse) {
        if (!window.confirm(`Remove "${requirement.title}" from this brief?`)) {
            return;
        }
        setSavingId(requirement.id);
        setError(null);
        try {
            await deleteRequirement(projectId, requirement.id);
            setNotice("Requirement removed.");
            await refreshProject();
        } catch (deleteError: unknown) {
            setError(getApiErrorMessage(deleteError));
        } finally {
            setSavingId(null);
        }
    }

    async function submitAnswer(
        event: FormEvent<HTMLFormElement>,
        clarification: ClarificationResponse,
    ) {
        event.preventDefault();
        const answer = answers[clarification.id] ?? clarification.answer ?? "";
        if (!answer.trim()) return;
        setSavingId(clarification.id);
        setError(null);
        try {
            await answerClarification(projectId, clarification.id, answer.trim());
            setNotice("Clarification answer saved.");
            await refreshProject();
        } catch (answerError: unknown) {
            setError(getApiErrorMessage(answerError));
        } finally {
            setSavingId(null);
        }
    }

    async function resolveQuestion(clarificationId: string) {
        setSavingId(clarificationId);
        setError(null);
        try {
            await resolveClarification(projectId, clarificationId);
            setNotice("Clarification resolved.");
            await refreshProject();
        } catch (resolveError: unknown) {
            setError(getApiErrorMessage(resolveError));
        } finally {
            setSavingId(null);
        }
    }

    async function copyBrief() {
        if (!data) return;
        const snapshot = data.snapshot;
        const sections = [
            `# ${data.project.name}`,
            snapshot?.projectOverview ?? "",
            `Original request:\n${data.project.originalRequest}`,
            "Requirements:",
            ...requirements.filter((item) => item.active).map((item) =>
                `- [${item.approvalStatus}] ${item.title} (${item.status === "CONFIRMED" ? "EXPLICIT" : item.status})${item.description ? `: ${item.description}` : ""}${data.evidence.filter((record) => record.requirementId === item.id && record.lifecycleStatus === "ACTIVE").map((record) => `\n  Evidence: "${record.sourceText}"`).join("")}`,
            ),
            "Clarifications:",
            ...clarifications.map((item) =>
                `- ${item.question}${item.answer ? ` — ${item.answer}` : " (unanswered)"}`,
            ),
            "Deliverables:",
            ...(snapshot?.suggestedDeliverables ?? []).map(
                (item) => `- ${item.title}: ${item.description}`,
            ),
        ];
        setCopying(true);
        try {
            await navigator.clipboard.writeText(
                sections.filter(Boolean).join("\n"),
            );
            setNotice("Brief copied to clipboard.");
        } catch {
            setError("Clipboard access was unavailable. Copy the brief text manually.");
        } finally {
            setCopying(false);
        }
    }

    function startEditing(requirement: RequirementResponse) {
        setEditingId(requirement.id);
        setEditTitle(requirement.title);
        setEditDescription(requirement.description ?? "");
    }

    function renderRequirement(
        requirement: RequirementResponse,
        classification: string,
        groupItems?: RequirementResponse[],
    ) {
        const editing = editingId === requirement.id;
        const busy = savingId === requirement.id;
        const groupIndex = groupItems?.findIndex(
            (item) => item.id === requirement.id,
        ) ?? -1;
        const animation = reviewAnimation?.id === requirement.id
            ? reviewAnimation : null;
        const requirementEvidence = data?.evidence.filter(
            (record) => record.requirementId === requirement.id
                && record.lifecycleStatus === "ACTIVE",
        ) ?? [];
        const proposalEvidence = data?.evidence.filter(
            (record) => record.requirementId === requirement.id
                && record.lifecycleStatus !== "ACTIVE",
        ) ?? [];
        const classificationLabel = classification === "CONFIRMED"
            ? "EXPLICIT" : classification;
        return (
            <article
                className={[
                    "brief-requirement",
                    draggedRequirementId === requirement.id
                        ? "brief-requirement--dragging" : "",
                    dragOverRequirementId === requirement.id
                        ? "brief-requirement--drop-target" : "",
                    animation?.phase === "collapse"
                        ? "brief-requirement--collapsing" : "",
                    animation?.phase === "moved"
                        ? "brief-requirement--moved" : "",
                ].filter(Boolean).join(" ")}
                key={requirement.id}
                onDragStart={(event) => {
                    if (!groupItems) return;
                    setDraggedRequirementId(requirement.id);
                    event.dataTransfer.effectAllowed = "move";
                    event.dataTransfer.setData("text/plain", requirement.id);
                    const cardBounds = event.currentTarget.getBoundingClientRect();
                    event.dataTransfer.setDragImage(
                        event.currentTarget,
                        event.clientX - cardBounds.left,
                        event.clientY - cardBounds.top,
                    );
                }}
                onDragEnter={() => setDragOverRequirementId(requirement.id)}
                onDragOver={(event) => {
                    if (groupItems) event.preventDefault();
                }}
                onDrop={(event) => {
                    if (groupItems) {
                        handleRequirementDrop(event, requirement, groupItems);
                    }
                }}
                onDragEnd={() => {
                    setDraggedRequirementId(null);
                    setDragOverRequirementId(null);
                }}
            >
                {editing ? (
                    <form className="brief-edit-form" onSubmit={saveRequirement}>
                        <label>
                            Requirement
                            <input
                                maxLength={200}
                                required
                                value={editTitle}
                                onChange={(event) => setEditTitle(event.target.value)}
                            />
                        </label>
                        <label>
                            Description
                            <textarea
                                maxLength={10000}
                                value={editDescription}
                                onChange={(event) =>
                                    setEditDescription(event.target.value)}
                            />
                        </label>
                        <div className="brief-action-row">
                            <button
                                className="brief-button brief-button--quiet"
                                type="button"
                                onClick={() => setEditingId(null)}
                            >
                                Cancel
                            </button>
                            <button
                                className="brief-button brief-button--primary"
                                type="submit"
                                disabled={busy}
                            >
                                <Save size={14} /> Save changes
                            </button>
                        </div>
                    </form>
                ) : (
                    <>
                        <div className="brief-requirement__heading">
                            <div>
                                <span className={`brief-classification brief-classification--${classificationLabel.toLowerCase()}`}>
                                    {classificationLabel}
                                </span>
                                <span className={`brief-approval brief-approval--${requirement.approvalStatus.toLowerCase()}`}>
                                    {requirement.approvalStatus}
                                </span>
                            </div>
                            <div className="brief-requirement__actions">
                                {groupItems && (
                                    <div className="brief-requirement__reorder">
                                        <span
                                            className="brief-requirement__drag-handle"
                                            draggable
                                            aria-hidden="true"
                                            title="Drag to reorder"
                                        >
                                            <GripVertical size={15} />
                                        </span>
                                        <button
                                            className="brief-icon-button brief-reorder-button"
                                            type="button"
                                            aria-label={`Move ${requirement.title} up`}
                                            title="Move up"
                                            disabled={busy || groupIndex <= 0}
                                            onClick={() => moveRequirementWithinGroup(
                                                requirement.id,
                                                groupIndex - 1,
                                                groupItems,
                                            )}
                                        >
                                            <ChevronUp size={14} />
                                        </button>
                                        <button
                                            className="brief-icon-button brief-reorder-button"
                                            type="button"
                                            aria-label={`Move ${requirement.title} down`}
                                            title="Move down"
                                            disabled={busy || groupIndex === groupItems.length - 1}
                                            onClick={() => moveRequirementWithinGroup(
                                                requirement.id,
                                                groupIndex + 1,
                                                groupItems,
                                            )}
                                        >
                                            <ChevronDown size={14} />
                                        </button>
                                    </div>
                                )}
                                {animation?.phase === "check"
                                    && animation.decision === "approve" && (
                                    <span
                                        className="brief-review-check"
                                        aria-label="Requirement approved"
                                    >
                                        <Check size={17} />
                                    </span>
                                )}
                                {animation?.phase === "check"
                                    && animation.decision === "reject" && (
                                    <span
                                        className="brief-review-cross"
                                        aria-label="Requirement rejected"
                                    >
                                        <X size={17} />
                                    </span>
                                )}
                                <button
                                    className="brief-icon-button"
                                    aria-label={`Edit ${requirement.title}`}
                                    title="Edit requirement"
                                    onClick={() => startEditing(requirement)}
                                >
                                    <Pencil size={14} />
                                </button>
                                <button
                                    className="brief-icon-button brief-icon-button--danger"
                                    aria-label={`Delete ${requirement.title}`}
                                    title="Delete requirement"
                                    disabled={busy}
                                    onClick={() => removeRequirement(requirement)}
                                >
                                    <Trash2 size={14} />
                                </button>
                            </div>
                        </div>
                        <h3>{requirement.title}</h3>
                        {requirement.description && (
                            <p className="brief-requirement__description type-body">
                                {requirement.description}
                            </p>
                        )}
                        {requirement.approvedTitle
                            && requirement.approvalStatus !== "APPROVED" && (
                            <div className="brief-wording-context">
                                <strong>Last approved version:</strong>{" "}
                                {requirement.approvedTitle}
                                {requirement.approvedDescription
                                    ? ` — ${requirement.approvedDescription}` : ""}
                            </div>
                        )}
                        {requirementEvidence.length > 0
                            ? requirementEvidence.map((record) => (
                                <blockquote className="brief-evidence" key={record.id}>
                                    “{record.sourceText}”
                                    <span>
                                        Exact source; offsets {record.startOffset ?? "—"}–{record.endOffset ?? "—"}
                                    </span>
                                </blockquote>
                            ))
                            : requirement.sourceText && (
                                <blockquote className="brief-evidence">
                                    “{requirement.sourceText}”
                                    <span>Source evidence</span>
                                </blockquote>
                            )}
                        {proposalEvidence.map((record) => (
                            <blockquote className="brief-evidence brief-evidence--proposal"
                                key={record.id}>
                                “{record.sourceText}”
                                <span>Scope proposal evidence, not active support; offsets {record.startOffset ?? "—"}–{record.endOffset ?? "—"}</span>
                            </blockquote>
                        ))}
                        {requirement.approvalStatus !== "APPROVED" && (
                            <div className="brief-action-row">
                                <button
                                    className="brief-button brief-button--quiet"
                                    disabled={busy}
                                    onClick={() => setRequirementApproval(
                                        requirement, "reject")}
                                >
                                    Reject suggestion
                                </button>
                                <button
                                    className="brief-button brief-button--primary"
                                    disabled={busy}
                                    onClick={() => setRequirementApproval(
                                        requirement, "approve")}
                                >
                                    {busy
                                        ? <LoaderCircle size={14} className="brief-spinner" />
                                        : <Check size={14} />}
                                    Approve
                                </button>
                            </div>
                        )}
                    </>
                )}
            </article>
        );
    }

    return (
        <div className="project-brief-page">
            <header className="brief-page-header">
                <div>
                    <h1>Project Brief</h1>
                    <p className="type-lead">Separate explicit source text, AI inferences, and client approval status.</p>
                </div>
                <div className="brief-header-controls">
                    <ProjectSelector
                        className="brief-project-picker"
                        label="Open project"
                        options={projects}
                        value={projectId}
                        includePlaceholder
                        onChange={selectProject}
                        disabled={projectsLoading}
                    />
                    {projectId && (
                        <Link
                            className="brief-button brief-button--quiet"
                            to={`/history?projectId=${projectId}`}
                        >
                            Brief history
                        </Link>
                    )}
                    {projectId && data && (
                        <HoldToConfirmButton
                            className="brief-delete-project-hold"
                            onConfirm={removeCurrentProject}
                            busy={deletingProject}
                            itemName={data.project.name}
                        />
                    )}
                </div>
            </header>

            {(error || notice) && (
                <div className="brief-toast-stack" aria-live="polite" aria-atomic="false">
                    {error && (
                        <div className="brief-toast brief-toast--error" role="alert">
                            <AlertCircle size={16} /><span>{error}</span>
                        </div>
                    )}
                    {notice && (
                        <div className="brief-toast brief-toast--notice" role="status">
                            <Check size={16} /><span>{notice}</span>
                        </div>
                    )}
                </div>
            )}

            <section className="brief-analysis-panel">
                <div className="brief-section-heading">
                    <div>
                        <h2>Analyze a client request</h2>
                        <p>AI findings are saved as pending suggestions for your review.</p>
                    </div>
                </div>
                <form onSubmit={analyzeRequest}>
                    <textarea
                        aria-label="Client project request"
                        value={requestText}
                        onChange={(event) => setRequestText(event.target.value)}
                        maxLength={10000}
                        placeholder="Paste the client's project request or email…"
                        required
                    />
                    <div className="brief-form-footer">
                        <span>{requestText.length.toLocaleString()} / 10,000</span>
                        <Magnetic>
                            <button
                                className="brief-button brief-button--primary"
                                type="submit"
                                disabled={analyzing || !requestText.trim()}
                            >
                                {analyzing
                                    ? <LoaderCircle size={15} className="brief-spinner" />
                                    : <FilePlus2 size={15} />}
                                {analyzing ? "Analyzing…" : "Analyze and create brief"}
                            </button>
                        </Magnetic>
                    </div>
                </form>
            </section>

            {dataLoading && (
                <div className="brief-loading-skeleton" role="status" aria-label="Loading saved brief">
                    <Skeleton width="42%" height={18} />
                    <Skeleton width="76%" height={12} />
                    <div className="brief-loading-skeleton__cards">
                        {[0, 1, 2].map((item) => (
                            <div className="brief-loading-skeleton__card" key={item}>
                                <Skeleton width="28%" height={10} />
                                <Skeleton width="65%" height={13} />
                                <Skeleton width="92%" height={9} />
                                <Skeleton width="78%" height={9} />
                            </div>
                        ))}
                    </div>
                </div>
            )}

            {!dataLoading && projectId && data && (
                <div className="brief-content">
                    <section className="brief-project-summary">
                        <div>
                            <h2 title={data.project.name}>
                                {shortProjectTitle(data.project.name)}
                            </h2>
                            <p className="type-body">
                                {data.snapshot?.projectOverview ?? "Overview not available."}
                            </p>
                        </div>
                        <button
                            className="brief-button brief-button--quiet"
                            onClick={copyBrief}
                            disabled={copying}
                        >
                            {copying
                                ? <LoaderCircle size={15} className="brief-spinner" />
                                : <Clipboard size={15} />}
                            Copy brief
                        </button>
                    </section>

                    <section className="brief-work-section">
                        <div className="brief-section-heading">
                            <div>
                                <h2>Requirements</h2>
                                <p>
                                    {requirements.filter((item) =>
                                        item.approvalStatus === "APPROVED").length}
                                    {" "}approved, {requirements.filter((item) =>
                                        item.approvalStatus === "PENDING").length} pending
                                </p>
                            </div>
                            <button
                                className="brief-button brief-button--quiet"
                                onClick={() => setNewRequirementOpen((current) => !current)}
                            >
                                <FilePlus2 size={14} /> Add requirement
                            </button>
                        </div>

                        {newRequirementOpen && (
                            <form className="brief-add-form" onSubmit={addRequirement}>
                                <label>
                                    Title
                                    <input
                                        maxLength={200}
                                        required
                                        value={newTitle}
                                        onChange={(event) => setNewTitle(event.target.value)}
                                    />
                                </label>
                                <label>
                                    Description
                                    <textarea
                                        maxLength={10000}
                                        value={newDescription}
                                        onChange={(event) =>
                                            setNewDescription(event.target.value)}
                                    />
                                </label>
                                <button
                                    className="brief-button brief-button--primary"
                                    type="submit"
                                    disabled={savingId === "new-requirement"}
                                >
                                    {savingId === "new-requirement"
                                        ? <LoaderCircle size={14} className="brief-spinner" />
                                        : <Check size={14} />}
                                    Save as pending
                                </button>
                            </form>
                        )}

                        {requirements.length === 0 ? (
                            <div className="brief-empty">
                                No requirements are saved for this project.
                            </div>
                        ) : (
                            <div className="brief-requirement-groups">
                                {requirementGroups.map((group) => {
                                    const groupRequirements = group.items;
                                    return groupRequirements.length > 0 ? (
                                        <section
                                            className="brief-requirement-group"
                                            key={group.label}
                                        >
                                            <h3>
                                                {group.label}
                                                <span>{groupRequirements.length}</span>
                                            </h3>
                                            <div className="brief-requirement-list">
                                                {groupRequirements.map((requirement) =>
                                                    renderRequirement(
                                                        requirement,
                                                        group.classification,
                                                        groupRequirements,
                                                    ),
                                                )}
                                            </div>
                                        </section>
                                    ) : null;
                                })}
                                {requirements
                                    .filter((item) => ![
                                        "CONFIRMED", "INFERRED", "UNCLEAR",
                                    ].includes(item.status))
                                    .map((item) => renderRequirement(item, item.status))}
                            </div>
                        )}
                    </section>

                    <section className="brief-work-section">
                        <div className="brief-section-heading">
                            <div>
                                <h2>Scope change proposals</h2>
                                <p>
                                    Rejected proposals remain recorded here; removal proposals
                                    use their own approval decision.
                                </p>
                            </div>
                        </div>
                        {scopeChanges.filter((change) =>
                            change.changeType === "REMOVED"
                            && change.reviewStatus === "ACCEPTED"
                            && change.removalReviewStatus === "PENDING").map((change) => (
                            <article className="brief-scope-change" key={change.id}>
                                <div className="brief-scope-change__heading">
                                    <span>REMOVAL PROPOSAL — PENDING APPROVAL</span>
                                    <strong>{change.title}</strong>
                                </div>
                                <p>{change.description}</p>
                                {change.originalText && (
                                    <blockquote>{change.originalText}</blockquote>
                                )}
                                <p className="brief-scope-change__source">
                                    Client request: {change.newClientRequest}
                                </p>
                                {change.evidence.map((item) => (
                                    <blockquote className="brief-evidence" key={item.id}>
                                        “{item.sourceText}”
                                        <span>Removal proposal evidence; offsets {item.startOffset ?? "—"}–{item.endOffset ?? "—"}</span>
                                    </blockquote>
                                ))}
                                <div className="brief-action-row">
                                    <button
                                        className="brief-button brief-button--quiet"
                                        disabled={savingId === change.id}
                                        onClick={() => setRemovalApproval(change, "reject")}
                                    >
                                        Reject removal
                                    </button>
                                    <button
                                        className="brief-button brief-button--primary"
                                        disabled={savingId === change.id}
                                        onClick={() => setRemovalApproval(change, "approve")}
                                    >
                                        {savingId === change.id
                                            ? <LoaderCircle size={14} className="brief-spinner" />
                                            : <Check size={14} />}
                                        Approve removal
                                    </button>
                                </div>
                            </article>
                        ))}
                        {scopeChanges.filter((change) =>
                            change.reviewStatus === "ACCEPTED"
                            && change.changeType !== "REMOVED"
                            && change.requirementReviewStatus === "PENDING").map((change) => (
                            <article className="brief-scope-change" key={`pending-${change.id}`}>
                                <div className="brief-scope-change__heading">
                                    <span>{change.changeType} — REQUIREMENT REVIEW PENDING</span>
                                    <strong>{change.title}</strong>
                                </div>
                                <p>{change.description}</p>
                                {change.originalText && (
                                    <blockquote>Original approved scope: {change.originalText}</blockquote>
                                )}
                                {change.proposedText && (
                                    <blockquote>Proposed change: {change.proposedText}</blockquote>
                                )}
                                <p className="brief-scope-change__source">
                                    Client request: {change.newClientRequest}
                                </p>
                                {change.evidence.map((item) => (
                                    <blockquote className="brief-evidence brief-evidence--proposal"
                                        key={item.id}>
                                        “{item.sourceText}”
                                        <span>Pending proposal evidence, not active support; offsets {item.startOffset ?? "—"}–{item.endOffset ?? "—"}</span>
                                    </blockquote>
                                ))}
                                <p>
                                    Review the requirement above using its normal Approve/Reject
                                    controls.
                                </p>
                            </article>
                        ))}
                        {scopeChanges.filter((change) =>
                            change.changeType === "REMOVED"
                            && change.reviewStatus === "ACCEPTED"
                            && change.removalReviewStatus === "APPROVED").map((change) => (
                            <article className="brief-scope-change" key={`approved-${change.id}`}>
                                <div className="brief-scope-change__heading">
                                    <span>REMOVAL APPROVED</span>
                                    <strong>{change.title}</strong>
                                </div>
                                <p>{change.description}</p>
                                {change.originalText && (
                                    <blockquote>{change.originalText}</blockquote>
                                )}
                                <p className="brief-scope-change__source">
                                    Client request: {change.newClientRequest}
                                </p>
                                {change.evidence.map((item) => (
                                    <blockquote className="brief-evidence" key={item.id}>
                                        “{item.sourceText}”
                                        <span>Removal proposal evidence; offsets {item.startOffset ?? "—"}–{item.endOffset ?? "—"}</span>
                                    </blockquote>
                                ))}
                            </article>
                        ))}
                        {scopeChanges.filter((change) =>
                            change.reviewStatus === "REJECTED"
                            || change.requirementReviewStatus === "REJECTED"
                            || change.removalReviewStatus === "REJECTED").map((change) => (
                            <article className="brief-scope-change brief-scope-change--rejected"
                                key={`rejected-${change.id}`}>
                                <div className="brief-scope-change__heading">
                                    <span>REJECTED — {change.changeType}</span>
                                    <strong>{change.title}</strong>
                                </div>
                                <p>{change.description}</p>
                                {change.originalText && (
                                    <blockquote>Original: {change.originalText}</blockquote>
                                )}
                                {change.proposedText && (
                                    <blockquote>Proposed: {change.proposedText}</blockquote>
                                )}
                                <p className="brief-scope-change__source">
                                    Client request: {change.newClientRequest}
                                </p>
                                <p><strong>Decision reason:</strong> {change.reason}</p>
                                {change.evidence.map((item) => (
                                    <blockquote className="brief-evidence" key={item.id}>
                                        “{item.sourceText}”
                                        <span>Proposal evidence; offsets {item.startOffset ?? "—"}–{item.endOffset ?? "—"}</span>
                                    </blockquote>
                                ))}
                                <span className="brief-scope-change__decision">
                                    {change.removalReviewStatus === "REJECTED"
                                        ? "Removal proposal rejected"
                                        : change.requirementReviewStatus === "REJECTED"
                                            ? "Requirement proposal rejected"
                                            : "Scope proposal rejected"}
                                </span>
                            </article>
                        ))}
                    </section>

                    <section className="brief-work-section">
                        <div className="brief-section-heading">
                            <div>
                                <h2>Clarifications and missing decisions</h2>
                                <p>Answer open questions before committing to unresolved scope.</p>
                            </div>
                        </div>
                        {clarifications.length === 0 ? (
                            <div className="brief-empty">No clarification questions were generated.</div>
                        ) : (
                            <div className="brief-clarification-list">
                                {clarifications.map((clarification) => (
                                    <article
                                        className="brief-clarification"
                                        key={clarification.id}
                                    >
                                        <div className="brief-clarification__topline">
                                            <span className={`brief-status brief-status--${clarification.status.toLowerCase()}`}>
                                                {clarification.status}
                                            </span>
                                            {clarification.context && (
                                                <span>{clarification.context}</span>
                                            )}
                                        </div>
                                        <h3>{clarification.question}</h3>
                                        {clarification.status !== "RESOLVED"
                                            && clarification.status !== "DISMISSED" && (
                                            <form onSubmit={(event) =>
                                                submitAnswer(event, clarification)}>
                                                <textarea
                                                    aria-label={`Answer: ${clarification.question}`}
                                                    maxLength={10000}
                                                    value={answers[clarification.id]
                                                        ?? clarification.answer ?? ""}
                                                    onChange={(event) =>
                                                        setAnswers((current) => ({
                                                            ...current,
                                                            [clarification.id]:
                                                                event.target.value,
                                                        }))}
                                                    placeholder="Record the client's answer…"
                                                />
                                                <div className="brief-action-row">
                                                    <button
                                                        className="brief-button brief-button--quiet"
                                                        type="submit"
                                                        disabled={savingId === clarification.id}
                                                    >
                                                        {savingId === clarification.id
                                                            ? <LoaderCircle size={14} className="brief-spinner" />
                                                            : <Save size={14} />}
                                                        {savingId === clarification.id ? "Saving…" : "Save answer"}
                                                    </button>
                                                    {clarification.status === "ANSWERED" && (
                                                        <button
                                                            className="brief-button brief-button--primary"
                                                            type="button"
                                                            disabled={savingId === clarification.id}
                                                            onClick={() =>
                                                                resolveQuestion(clarification.id)}
                                                        >
                                                            {savingId === clarification.id
                                                                ? <LoaderCircle size={14} className="brief-spinner" />
                                                                : <Check size={14} />}
                                                            {savingId === clarification.id ? "Resolving…" : "Resolve question"}
                                                        </button>
                                                    )}
                                                </div>
                                            </form>
                                        )}
                                        {clarification.status === "RESOLVED"
                                            && clarification.answer && (
                                            <p className="brief-answer">
                                                <strong>Recorded answer:</strong> {clarification.answer}
                                            </p>
                                        )}
                                    </article>
                                ))}
                            </div>
                        )}
                    </section>

                    <section className="brief-work-section">
                        <div className="brief-section-heading">
                            <div>
                                <h2>Suggested deliverables</h2>
                                <p>AI suggestions only; confirm before treating these as commitments.</p>
                            </div>
                        </div>
                        {(data.snapshot?.suggestedDeliverables ?? []).length === 0 ? (
                            <div className="brief-empty">No deliverables were suggested.</div>
                        ) : (
                            <ul className="brief-deliverables">
                                {data.snapshot?.suggestedDeliverables?.map((item) => (
                                    <li key={item.tempId}>
                                        <span className="brief-checkbox" aria-hidden="true" />
                                        <span>
                                            <strong>{item.title}</strong>
                                            <small>{item.description}</small>
                                        </span>
                                        <em>AI suggestion</em>
                                    </li>
                                ))}
                            </ul>
                        )}
                    </section>

                    {(data.snapshot?.conflicts?.length ?? 0) > 0 && (
                        <section className="brief-work-section">
                            <div className="brief-section-heading">
                                <div>
                                    <h2>Potential conflicts</h2>
                                    <p>Review these statements with the client.</p>
                                </div>
                            </div>
                            <ul className="brief-conflicts">
                                {data.snapshot?.conflicts?.map((conflict, index) => (
                                    <li key={index}>
                                        {typeof conflict === "string"
                                            ? conflict : conflict.description}
                                    </li>
                                ))}
                            </ul>
                        </section>
                    )}

                    <p className="brief-version-note">
                        Current brief version: v{data.versions[0]?.versionLabel ?? "1.0"}
                        {" — "}
                        <Link to={`/history?projectId=${projectId}`}>
                            View version history
                        </Link>
                    </p>
                </div>
            )}

            {!projectsLoading && !dataLoading && !projectId && projects.length === 0 && (
                <div className="brief-empty brief-empty--start">
                    <FilePlus2 size={22} />
                    <strong>Your first brief starts with a client request.</strong>
                    <span>Paste the request above to analyze it and save a project.</span>
                </div>
            )}
            {!projectsLoading && !dataLoading && projectId && !data && !error && (
                <div className="brief-empty">No saved brief data is available for this project.</div>
            )}
        </div>
    );
}

export default ProjectBriefPage;
