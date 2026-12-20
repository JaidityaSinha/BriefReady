import { useEffect, useMemo, useState, type FormEvent } from "react";
import {
    AlertCircle,
    Check,
    Clipboard,
    FilePlus2,
    LoaderCircle,
    Pencil,
    Save,
    Trash2,
} from "lucide-react";
import { Link, useSearchParams } from "react-router-dom";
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

    const requirements = data?.requirements.filter((item) => item.active)
        ?? EMPTY_REQUIREMENTS;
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

    async function removeCurrentProject() {
        const projectName = data?.project.name
            ?? projects.find((project) => project.id === projectId)?.name;
        if (!projectId || !projectName) return;

        const confirmed = window.confirm(
            `Delete "${projectName}" and all of its requirements, evidence, decisions, and brief history? This cannot be undone.`,
        );
        if (!confirmed) return;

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
        setSavingId(requirement.id);
        setError(null);
        try {
            await reviewRequirement(projectId, requirement.id, decision);
            setNotice(
                decision === "approve"
                    ? "Requirement approved."
                    : "Requirement rejected.",
            );
            await refreshProject();
        } catch (reviewError: unknown) {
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
    ) {
        const editing = editingId === requirement.id;
        const busy = savingId === requirement.id;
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
            <article className="brief-requirement" key={requirement.id}>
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
                            <p className="brief-requirement__description">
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
                                        Exact source · offsets {record.startOffset ?? "—"}–{record.endOffset ?? "—"}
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
                                <span>Scope proposal evidence · not active support · offsets {record.startOffset ?? "—"}–{record.endOffset ?? "—"}</span>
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
                    <p className="brief-eyebrow">REQUIREMENTS WORKSPACE</p>
                    <h1>Project Brief</h1>
                    <p>Separate explicit source text, AI inferences, and client approval status.</p>
                </div>
                <div className="brief-header-controls">
                    <label className="brief-project-picker">
                        <span>Open project</span>
                        <select
                            value={projectId}
                            onChange={(event) => selectProject(event.target.value)}
                            disabled={projectsLoading}
                        >
                            <option value="">Select a project</option>
                            {projects.map((project) => (
                                <option key={project.id} value={project.id}>
                                    {project.name}
                                </option>
                            ))}
                        </select>
                    </label>
                    {projectId && (
                        <Link
                            className="brief-button brief-button--quiet"
                            to={`/history?projectId=${projectId}`}
                        >
                            Brief history
                        </Link>
                    )}
                    {projectId && data && (
                        <button
                            className="brief-button brief-button--danger"
                            type="button"
                            disabled={deletingProject}
                            onClick={() => void removeCurrentProject()}
                        >
                            {deletingProject ? (
                                <LoaderCircle
                                    size={14}
                                    className="brief-spinner"
                                />
                            ) : (
                                <Trash2 size={14} />
                            )}
                            Delete project
                        </button>
                    )}
                </div>
            </header>

            {error && (
                <div className="brief-alert brief-alert--error" role="alert">
                    <AlertCircle size={16} /><span>{error}</span>
                </div>
            )}
            {notice && (
                <div className="brief-alert brief-alert--notice" role="status">
                    <Check size={16} /><span>{notice}</span>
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
                    </div>
                </form>
            </section>

            {dataLoading && (
                <div className="brief-empty" role="status">
                    <LoaderCircle size={18} className="brief-spinner" />
                    Loading saved brief…
                </div>
            )}

            {!dataLoading && projectId && data && (
                <div className="brief-content">
                    <section className="brief-project-summary">
                        <div>
                            <p className="brief-eyebrow">PROJECT OVERVIEW</p>
                            <h2>{data.project.name}</h2>
                            <p>{data.snapshot?.projectOverview ?? "Overview not available."}</p>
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
                                    {" "}approved · {requirements.filter((item) =>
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
                                    <span>REMOVAL PROPOSAL · PENDING APPROVAL</span>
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
                                        <span>Removal proposal evidence · offsets {item.startOffset ?? "—"}–{item.endOffset ?? "—"}</span>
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
                                    <span>{change.changeType} · REQUIREMENT REVIEW PENDING</span>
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
                                        <span>Pending proposal evidence · not active support · offsets {item.startOffset ?? "—"}–{item.endOffset ?? "—"}</span>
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
                                        <span>Removal proposal evidence · offsets {item.startOffset ?? "—"}–{item.endOffset ?? "—"}</span>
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
                                    <span>REJECTED · {change.changeType}</span>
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
                                        <span>Proposal evidence · offsets {item.startOffset ?? "—"}–{item.endOffset ?? "—"}</span>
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
                                                        Save answer
                                                    </button>
                                                    {clarification.status === "ANSWERED" && (
                                                        <button
                                                            className="brief-button brief-button--primary"
                                                            type="button"
                                                            disabled={savingId === clarification.id}
                                                            onClick={() =>
                                                                resolveQuestion(clarification.id)}
                                                        >
                                                            <Check size={14} />
                                                            Resolve question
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
                        {" · "}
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
