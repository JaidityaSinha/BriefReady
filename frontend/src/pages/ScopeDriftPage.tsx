import { useEffect, useMemo, useRef, useState, type FormEvent } from "react";
import { AlertCircle, Check, LoaderCircle, Radar, X } from "lucide-react";
import {
    analyzeScopeDrift,
    getApiErrorMessage,
    getProjectScopeChanges,
    getProjects,
    reviewScopeChange,
} from "../services/projectApi";
import Magnetic from "../components/ui/Magnetic";
import ProjectSelector from "../components/ui/ProjectSelector";
import Skeleton from "../components/ui/Skeleton";
import { useSearchParams } from "react-router-dom";
import type { ProjectSummary, ScopeChangeResponse } from "../types/api";
import { useRefetchOnFocus } from "../hooks/useRefetchOnFocus";
import { apiDateTimeValue, formatIstDateTime } from "../utils/dateTime";
import {
    closeReviewAudio,
    playApprovalChime,
    playRejectionCue,
    prepareReviewAudio,
} from "../utils/reviewFeedback";
import "./ScopeDriftPage.css";

const EMPTY_CHANGES: ScopeChangeResponse[] = [];

function ScopeDriftPage() {
    const refreshVersion = useRefetchOnFocus();
    const [searchParams, setSearchParams] = useSearchParams();
    const projectId = searchParams.get("projectId") ?? "";
    const [projects, setProjects] = useState<ProjectSummary[]>([]);
    const [projectsLoading, setProjectsLoading] = useState(true);
    const [changes, setChanges] = useState<ScopeChangeResponse[]>(EMPTY_CHANGES);
    const [requestText, setRequestText] = useState("");
    const [changesLoading, setChangesLoading] = useState(false);
    const [analyzing, setAnalyzing] = useState(false);
    const [reviewingId, setReviewingId] = useState<string | null>(null);
    const [error, setError] = useState<string | null>(null);
    const [notice, setNotice] = useState<string | null>(null);
    const [noticeTone, setNoticeTone] = useState<"success" | "rejected">("success");
    const [decisionAnimation, setDecisionAnimation] = useState<{
        id: string;
        decision: "accept" | "reject";
    } | null>(null);
    const decisionTimeout = useRef<number | null>(null);

    useEffect(() => () => {
        if (decisionTimeout.current != null) window.clearTimeout(decisionTimeout.current);
    }, []);

    useEffect(() => {
        let active = true;
        getProjects()
            .then((result) => {
                if (!active) return;
                setProjects(result);
                setChangesLoading(result.length > 0);
                setSearchParams((current) => {
                    if (current.get("projectId") || !result[0]) return current;
                    const next = new URLSearchParams(current);
                    next.set("projectId", result[0].id);
                    return next;
                }, { replace: true });
            })
            .catch((loadError: unknown) => {
                if (active) setError(getApiErrorMessage(loadError));
            })
            .finally(() => {
                if (active) setProjectsLoading(false);
            });
        return () => {
            active = false;
        };
    }, [refreshVersion, setSearchParams]);

    useEffect(() => {
        if (!notice && !error) return;
        const timeout = window.setTimeout(() => {
            setNotice(null);
            setError(null);
        }, 2500);
        return () => window.clearTimeout(timeout);
    }, [notice, error]);

    useEffect(() => {
        if (!projectId) {
            setChanges(EMPTY_CHANGES);
            setChangesLoading(false);
            return;
        }
        let active = true;
        getProjectScopeChanges(projectId)
            .then((result) => {
                if (active) setChanges(result);
            })
            .catch((loadError: unknown) => {
                if (active) setError(getApiErrorMessage(loadError));
            })
            .finally(() => {
                if (active) setChangesLoading(false);
            });
        return () => {
            active = false;
        };
    }, [projectId, refreshVersion]);

    const selectedProject = useMemo(
        () => projects.find((project) => project.id === projectId),
        [projects, projectId],
    );
    const pendingCount = changes.filter(
        (change) => change.reviewStatus === "PENDING",
    ).length;

    function selectProject(nextProjectId: string) {
        setSearchParams(nextProjectId ? { projectId: nextProjectId } : {});
        setChanges(EMPTY_CHANGES);
        setChangesLoading(Boolean(nextProjectId));
        setError(null);
    }

    async function runAnalysis(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        if (!projectId || !requestText.trim()) return;

        setAnalyzing(true);
        setError(null);
        setNotice(null);
        setNoticeTone("success");
        try {
            const result = await analyzeScopeDrift(projectId, requestText);
            setChanges((current) => {
                const existing = new Set(current.map((change) => change.id));
                return [
                    ...result.changes,
                    ...current.filter((change) => !existing.has(change.id)),
                ];
            });
            setRequestText("");
            setNotice(
                result.changes.length
                    ? `${result.changes.length} proposed change${result.changes.length === 1 ? "" : "s"} added for review.`
                    : "No scope changes were detected.",
            );
        } catch (analysisError: unknown) {
            setError(getApiErrorMessage(analysisError));
        } finally {
            setAnalyzing(false);
        }
    }

    async function reviewChange(
        change: ScopeChangeResponse,
        decision: "accept" | "reject",
    ) {
        const confirmed = decision === "accept"
            && change.changeType === "CONFLICTING"
            ? window.confirm(
                `Warning: this proposal conflicts with an existing approved requirement.\n\nOriginal requirement:\n${change.originalText ?? "Not available"}\n\nProposed change:\n${change.proposedText ?? change.description}\n\nAdd this change to the Project Brief for review?`,
            )
            : decision === "accept";
        if (decision === "accept" && !confirmed) return;

        const reviewAudio = prepareReviewAudio();
        setReviewingId(change.id);
        setError(null);
        setNotice(null);
        try {
            const updated = await reviewScopeChange(
                projectId,
                change.id,
                decision,
                confirmed,
            );
            setChanges((current) =>
                current.map((change) => change.id === updated.id ? updated : change),
            );
            if (reviewAudio) {
                if (decision === "accept") playApprovalChime(reviewAudio);
                else playRejectionCue(reviewAudio);
            }
            setNoticeTone(decision === "accept" ? "success" : "rejected");
            setNotice(
                decision === "accept"
                    ? change.changeType === "REMOVED"
                        ? "Removal proposal added to the Project Brief for approval."
                        : "Change added to the Project Brief as a pending requirement review."
                    : "Proposal rejected and recorded in the Project Brief's rejected scope changes.",
            );
            setDecisionAnimation({ id: change.id, decision });
            if (decisionTimeout.current != null) window.clearTimeout(decisionTimeout.current);
            decisionTimeout.current = window.setTimeout(() => setDecisionAnimation((current) =>
                current?.id === change.id && current.decision === decision ? null : current), 720);
        } catch (reviewError: unknown) {
            closeReviewAudio(reviewAudio);
            setDecisionAnimation(null);
            setError(getApiErrorMessage(reviewError));
        } finally {
            setReviewingId(null);
        }
    }

    return (
        <div className="scope-drift-page">
            <header className="scope-drift-header">
                <div>
                    <h1>Scope Drift Radar</h1>
                    <p className="scope-drift-description type-lead">
                        Compare new client requests with approved requirements. Every
                        detected change stays a proposal until a person reviews it.
                    </p>
                </div>
                <ProjectSelector
                    className="scope-project-picker"
                    label="Project"
                    options={projects}
                    value={projectId}
                    placeholder="No projects"
                    onChange={selectProject}
                    disabled={projectsLoading || projects.length === 0}
                />
            </header>

            {(error || notice) && (
                <div className="scope-toast-stack" aria-live="polite" aria-atomic="false">
                    {error && (
                        <div className="scope-toast scope-toast--error" role="alert">
                            <AlertCircle size={17} />
                            <span>{error}</span>
                        </div>
                    )}
                    {notice && (
                        <div className={`scope-toast scope-toast--notice${noticeTone === "rejected" ? " scope-toast--rejected" : ""}`} role="status">
                            <Check size={17} />
                            <span>{notice}</span>
                        </div>
                    )}
                </div>
            )}

            {projectsLoading ? (
                <div className="scope-loading-skeleton" role="status" aria-label="Loading projects">
                    <Skeleton width="38%" height={17} />
                    <Skeleton width="72%" height={11} />
                    <Skeleton width="100%" height={90} />
                </div>
            ) : projects.length === 0 ? (
                <section className="scope-empty">
                    <Radar size={24} />
                    <h2>No projects yet</h2>
                    <p>Create a project and approve its requirements before comparing new requests.</p>
                </section>
            ) : (
                <>
                    <section className="scope-analysis-panel">
                        <div className="scope-section-heading">
                            <div>
                                <h2>Compare a new request</h2>
                                <p>
                                    Baseline: {selectedProject?.name ?? "Selected project"},
                                    {" "}approved requirements only
                                </p>
                            </div>
                        </div>
                        <form onSubmit={runAnalysis}>
                            <label htmlFor="scope-request">New client request</label>
                            <textarea
                                id="scope-request"
                                value={requestText}
                                onChange={(event) => setRequestText(event.target.value)}
                                placeholder="Paste the client's latest request or message…"
                                maxLength={10000}
                                required
                            />
                            <div className="scope-form-footer">
                                <span>{requestText.length.toLocaleString()} / 10,000</span>
                                <Magnetic>
                                    <button
                                        className="scope-primary-button"
                                        type="submit"
                                        disabled={analyzing || !requestText.trim()}
                                    >
                                        {analyzing
                                            ? <LoaderCircle size={16} className="scope-spinner" />
                                            : <Radar size={16} />}
                                        {analyzing ? "Analyzing…" : "Analyze request"}
                                    </button>
                                </Magnetic>
                            </div>
                        </form>
                    </section>

                    <section className="scope-changes-section">
                        <div className="scope-section-heading">
                            <div>
                                <h2>Detected changes</h2>
                                <p>
                                    {pendingCount} pending review
                                    {pendingCount === 1 ? "" : "s"}
                                </p>
                            </div>
                            <span className="scope-change-count">
                                {changes.length} total
                            </span>
                        </div>

                        {changesLoading ? (
                            <div className="scope-loading-skeleton" role="status" aria-label="Loading saved changes">
                                {[0, 1].map((item) => (
                                    <div className="scope-loading-skeleton__card" key={item}>
                                        <Skeleton width="25%" height={10} />
                                        <Skeleton width="58%" height={14} />
                                        <Skeleton width="92%" height={9} />
                                        <Skeleton width="76%" height={9} />
                                    </div>
                                ))}
                            </div>
                        ) : changes.length === 0 ? (
                            <div className="scope-empty">
                                <Radar size={23} />
                                <h3>No changes to review</h3>
                                <p>Run an analysis to compare a new request with this approved brief.</p>
                            </div>
                        ) : (
                            <div className="scope-change-list">
                                {changes.map((change) => (
                                    <article className="scope-change" key={change.id}>
                                        <div className="scope-change__topline">
                                            <div className="scope-change__badges">
                                                <span className={`scope-type scope-type--${change.changeType.toLowerCase()}`}>
                                                    {change.changeType}
                                                </span>
                                                <span className={`scope-impact scope-impact--${change.impact.toLowerCase()}`}>
                                                    {change.impact} impact
                                                </span>
                                            </div>
                                            <span className={`scope-review scope-review--${change.reviewStatus.toLowerCase()}`}>
                                                {change.reviewStatus.toLowerCase()}
                                            </span>
                                        </div>
                                        {change.changeType === "REMOVED"
                                            && change.reviewStatus === "ACCEPTED"
                                            && change.removalReviewStatus && (
                                            <p className="scope-change__decision">
                                                Removal review: {change.removalReviewStatus.toLowerCase()}
                                            </p>
                                        )}
                                        {change.requirementReviewStatus && (
                                            <p className="scope-change__decision">
                                                Requirement review: {change.requirementReviewStatus.toLowerCase()}
                                            </p>
                                        )}
                                        <h3>{change.title}</h3>
                                        <p className="scope-change__description type-body">
                                            {change.description}
                                        </p>
                                        {change.originalText && (
                                            <div className="scope-wording">
                                                <span>Original approved requirement</span>
                                                <p>{change.originalText}</p>
                                            </div>
                                        )}
                                        {change.proposedText && (
                                            <div className="scope-wording scope-wording--proposed">
                                                <span>
                                                    {change.reviewStatus === "ACCEPTED"
                                                        ? "Proposed change — added to brief"
                                                        : "Proposed change"}
                                                </span>
                                                <p>{change.proposedText}</p>
                                            </div>
                                        )}
                                        {change.changeType === "CONFLICTING"
                                            && change.reviewStatus === "PENDING" && (
                                            <div className="scope-conflict-warning" role="note">
                                                This proposal conflicts with an existing approved
                                                requirement. Adding it requires explicit confirmation
                                                and sends the updated requirement for review.
                                            </div>
                                        )}
                                        {change.evidence.map((item) => (
                                            <div className="scope-wording" key={item.id}>
                                                <span>Evidence from this client request; offsets {item.startOffset ?? "—"}–{item.endOffset ?? "—"}</span>
                                                <p>{item.sourceText}</p>
                                            </div>
                                        ))}
                                        <div className="scope-wording scope-wording--proposed">
                                            <span>Client's new request; exact text</span>
                                            <p>{change.newClientRequest}</p>
                                        </div>
                                        {change.affectedRequirementIds.length > 0 && (
                                            <p className="scope-affected">
                                                Affects {change.affectedRequirementIds.length} approved
                                                requirement{change.affectedRequirementIds.length === 1 ? "" : "s"}
                                            </p>
                                        )}
                                        <p className="scope-change__reason type-body">
                                            <strong>Why flagged:</strong> {change.reason}
                                        </p>
                                        {decisionAnimation?.id === change.id && (
                                            <span className={`scope-decision-animation scope-decision-animation--${decisionAnimation.decision}`}>
                                                <span className="scope-decision-animation__icon">
                                                    {decisionAnimation.decision === "accept" ? <Check size={17} /> : <X size={17} />}
                                                </span>
                                                <span>{decisionAnimation.decision === "accept" ? "Accepted" : "Rejected"}</span>
                                            </span>
                                        )}
                                        <div className="scope-change__footer">
                                            <time dateTime={apiDateTimeValue(change.createdAt)}>
                                                {formatIstDateTime(change.createdAt)}
                                            </time>
                                            {change.reviewStatus === "PENDING" && (
                                                <div className="scope-review-actions">
                                                    <button
                                                        type="button"
                                                        className="scope-secondary-button"
                                                        disabled={reviewingId !== null}
                                                        onClick={() => reviewChange(change, "reject")}
                                                    >
                                                        {reviewingId === change.id
                                                            ? <LoaderCircle size={15} className="scope-spinner" />
                                                            : <X size={15} />}
                                                        Reject
                                                    </button>
                                                    <button
                                                        type="button"
                                                        className="scope-primary-button"
                                                        disabled={reviewingId !== null}
                                                        onClick={() => reviewChange(change, "accept")}
                                                    >
                                                        {reviewingId === change.id
                                                            ? <LoaderCircle size={15} className="scope-spinner" />
                                                            : <Check size={15} />}
                                                        Add to Project Brief
                                                    </button>
                                                </div>
                                            )}
                                        </div>
                                    </article>
                                ))}
                            </div>
                        )}
                    </section>
                </>
            )}
        </div>
    );
}

export default ScopeDriftPage;
