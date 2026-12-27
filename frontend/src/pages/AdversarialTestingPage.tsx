import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { AlertTriangle, Check, CircleAlert, LoaderCircle, Play, RotateCcw, ShieldCheck, X } from "lucide-react";
import { Link, useSearchParams } from "react-router-dom";
import { useAuth } from "../contexts/useAuth";
import Skeleton from "../components/ui/Skeleton";
import {
    getAdversarialRuns,
    getApiErrorMessage,
    getProjects,
    getTeamMembers,
    resolveAdversarialFindings,
    retryAdversarialAnalyst,
    reviewAdversarialFinding,
    startAdversarialRun,
} from "../services/projectApi";
import type { AdversarialRun, ProjectRole, ProjectSummary } from "../types/api";
import {
    closeReviewAudio,
    playApprovalChime,
    playRejectionCue,
    prepareReviewAudio,
} from "../utils/reviewFeedback";

function AdversarialTestingPage() {
    const [params, setParams] = useSearchParams();
    const projectId = params.get("projectId") ?? "";
    const { user } = useAuth();
    const [projects, setProjects] = useState<ProjectSummary[]>([]);
    const [projectsLoaded, setProjectsLoaded] = useState(false);
    const [runs, setRuns] = useState<AdversarialRun[]>([]);
    const [loadedRunsProjectId, setLoadedRunsProjectId] = useState<string | null>(null);
    const [runId, setRunId] = useState("");
    const [role, setRole] = useState<ProjectRole | null>(null);
    const [error, setError] = useState("");
    const [toast, setToast] = useState<{ message: string; tone: "success" | "neutral" } | null>(null);
    const [decisionAnimation, setDecisionAnimation] = useState<{
        findingId: string;
        decision: "ACCEPTED" | "REJECTED";
    } | null>(null);
    const [startingRun, setStartingRun] = useState(false);
    const [resolutionDrafts, setResolutionDrafts] = useState<Record<string, Record<string, string>>>({});
    const [responseDrafts, setResponseDrafts] = useState<Record<string, string>>({});
    const [staleToast, setStaleToast] = useState("");
    const watchedRunIds = useRef(new Set<string>());
    const notifiedRunIds = useRef(new Set<string>());
    const toastTimeout = useRef<number | null>(null);
    const decisionTimeout = useRef<number | null>(null);
    const active = runs.find((run) => run.id === runId) ?? runs[0];
    const projectsLoading = !projectsLoaded;
    const runsLoading = Boolean(projectId && loadedRunsProjectId !== projectId);
    const draftKey = `${projectId}:${active?.id ?? ""}`;
    const resolutions = resolutionDrafts[draftKey] ?? {};
    const busy = runs.some((run) => run.status === "PENDING" || run.status === "RUNNING");
    const canResolve = role === "OWNER" || role === "PROJECT_MANAGER";
    const showToast = useCallback((message: string, tone: "success" | "neutral" = "success") => {
        setToast({ message, tone });
        if (toastTimeout.current != null) window.clearTimeout(toastTimeout.current);
        toastTimeout.current = window.setTimeout(() => setToast(null), 4200);
    }, []);
    const updateRuns = useCallback((items: AdversarialRun[]) => {
        items.forEach((run) => {
            const allAnalystsDone = run.analysts.length === 4
                && run.analysts.every((analyst) => analyst.status === "COMPLETED" || analyst.status === "FAILED");
            if (!watchedRunIds.current.has(run.id) || !allAnalystsDone || notifiedRunIds.current.has(run.id)) return;
            notifiedRunIds.current.add(run.id);
            const completed = run.analysts.filter((analyst) => analyst.status === "COMPLETED").length;
            const failed = run.analysts.length - completed;
            showToast(`All 4 analysts are done: ${completed} completed, ${failed} failed.`, failed ? "neutral" : "success");
        });
        setRuns(items);
    }, [showToast]);

    useEffect(() => () => {
        if (toastTimeout.current != null) window.clearTimeout(toastTimeout.current);
        if (decisionTimeout.current != null) window.clearTimeout(decisionTimeout.current);
    }, []);

    useEffect(() => {
        let live = true;
        getProjects().then((items) => {
            if (!live) return;
            setProjects(items);
            if (items[0]) {
                setParams((current) => {
                    if (current.get("projectId")) return current;
                    const next = new URLSearchParams(current);
                    next.set("projectId", items[0].id);
                    return next;
                }, { replace: true });
            }
        }).catch((reason: unknown) => {
            if (live) setError(getApiErrorMessage(reason));
        }).finally(() => {
            if (live) setProjectsLoaded(true);
        });
        return () => { live = false; };
    }, [setParams]);

    useEffect(() => {
        if (!projectId) return;
        let live = true;
        let initialLoad = true;
        const load = async () => {
            try {
                const [items, members] = await Promise.all([
                    getAdversarialRuns(projectId), getTeamMembers(projectId),
                ]);
                if (!live) return;
                updateRuns(items);
                setRunId((current) => current && items.some((run) => run.id === current)
                    ? current : items[0]?.id ?? "");
                setRole(members.find((member) => member.userId === user?.id)?.role ?? null);
                const stale = items.find((run) => run.stale);
                if (stale) {
                    const key = `briefready-stale-toast-${stale.id}`;
                    if (!localStorage.getItem(key)) {
                        setStaleToast("Project context changed since this analysis. Review the latest brief and start a new run when ready.");
                        localStorage.setItem(key, "shown");
                    }
                }
            } catch (reason: unknown) {
                if (live) {
                    setError(getApiErrorMessage(reason));
                    setRuns([]);
                    setRunId("");
                }
            } finally {
                if (live && initialLoad) {
                    initialLoad = false;
                    setLoadedRunsProjectId(projectId);
                }
            }
        };
        void load();
        const interval = window.setInterval(() => void load(), 3500);
        return () => { live = false; window.clearInterval(interval); };
    }, [projectId, user?.id, updateRuns]);

    const action = async (fn: () => Promise<unknown>, message: string): Promise<boolean> => {
        try {
            setError("");
            await fn();
            showToast(message);
            if (projectId) updateRuns(await getAdversarialRuns(projectId));
            return true;
        } catch (reason: unknown) {
            setError(getApiErrorMessage(reason));
            return false;
        }
    };
    const runAnalysis = async () => {
        setStartingRun(true);
        setError("");
        try {
            const started = await startAdversarialRun(projectId);
            watchedRunIds.current.add(started.id);
            showToast("Adversarial analysis started.", "neutral");
            updateRuns(await getAdversarialRuns(projectId));
        } catch (reason: unknown) {
            setError(getApiErrorMessage(reason));
        } finally {
            setStartingRun(false);
        }
    };
    const reviewFinding = async (findingId: string, decision: "ACCEPTED" | "REJECTED") => {
        if (!active) return;
        const reviewAudio = prepareReviewAudio();
        const explanation = responseDrafts[findingId]?.trim() || undefined;
        const succeeded = await action(
            () => reviewAdversarialFinding(projectId, active.id, findingId, decision, explanation),
            `Finding ${decision.toLowerCase()} and saved in review history.`,
        );
        if (!succeeded) {
            closeReviewAudio(reviewAudio);
            return;
        }
        if (reviewAudio) {
            if (decision === "ACCEPTED") playApprovalChime(reviewAudio);
            else playRejectionCue(reviewAudio);
        }
        setResponseDrafts((current) => ({ ...current, [findingId]: "" }));
        setDecisionAnimation({ findingId, decision });
        if (decisionTimeout.current != null) window.clearTimeout(decisionTimeout.current);
        decisionTimeout.current = window.setTimeout(() => setDecisionAnimation((current) =>
            current?.findingId === findingId && current.decision === decision ? null : current), 720);
    };
    const pending = useMemo(
        () => active?.findings.filter((finding) => finding.reviewStatus === "PENDING") ?? [],
        [active],
    );

    return <section className="adversarial-workspace">
        <header className="page-heading">
            <div><p className="eyebrow">INTELLIGENCE</p><h1>Adversarial Testing</h1>
                <p>Review overlooked risks, assumptions, and failure scenarios in the current project brief.</p></div>
            <select aria-label="Project" value={projectId} disabled={projectsLoading || projects.length === 0} onChange={(event) => setParams({ projectId: event.target.value })}>
                {projects.map((project) => <option key={project.id} value={project.id}>{project.name}</option>)}
            </select>
        </header>
        {error && <p role="alert" className="page-error">{error}</p>}
        {toast && <div className={`adversarial-toast-stack adversarial-toast-stack--${toast.tone}`} role="status" aria-live="polite">
            {toast.tone === "success" ? <Check size={17}/> : <CircleAlert size={17}/>}<span>{toast.message}</span>
        </div>}
        {staleToast && <div className="stale-toast" role="status"><AlertTriangle size={17}/>{staleToast}
            <button onClick={() => setStaleToast("")} aria-label="Dismiss stale notification"><X size={15}/></button>
        </div>}
        <div className="adversarial-actions">
            <button className="primary-button" disabled={!projectId || busy || startingRun}
                onClick={() => void runAnalysis()}>
                {busy || startingRun ? <LoaderCircle size={16} className="adversarial-spinner"/> : <Play size={16}/>}
                {startingRun ? "Starting analysis…" : busy ? "Analysis running…" : "Run analysis"}
            </button>
            <Link className="secondary-button" to={`/adversarial-graph?projectId=${projectId}`}>Open Adversarial Graph</Link>
            {active && <select aria-label="Analysis run" value={active.id} onChange={(event) => setRunId(event.target.value)}>
                {runs.map((run) => <option key={run.id} value={run.id}>{new Date(run.createdAt).toLocaleString()} · {run.status}</option>)}
            </select>}
        </div>
        {projectsLoading || (Boolean(projectId) && runsLoading) ? (
            <section className="adversarial-loading-skeleton" role="status" aria-label="Loading adversarial analysis">
                <div className="adversarial-loading-skeleton__summary">
                    {[0, 1, 2].map((item) => <div key={item}><Skeleton width="45%" height={9} /><Skeleton width="68%" height={14} /></div>)}
                </div>
                <div className="adversarial-loading-skeleton__analysts">
                    {[0, 1, 2, 3].map((item) => <div key={item}><Skeleton width="58%" height={12} /><Skeleton width="75%" height={9} /></div>)}
                </div>
                <div className="adversarial-loading-skeleton__findings">
                    <Skeleton width="25%" height={15} />
                    {[0, 1].map((item) => <div key={item}><Skeleton width="34%" height={10} /><Skeleton width="62%" height={14} /><Skeleton width="92%" height={9} /><Skeleton width="80%" height={9} /></div>)}
                </div>
            </section>
        ) : active ? <>
            <section className="run-summary">
                <div><span>Run status</span><strong>{active.status}</strong></div>
                <div><span>Context hash</span><code>{active.contentHash.slice(0, 16)}…</code></div>
                <div><span>Analyst outcomes</span><strong>{active.analysts.filter((analyst) => analyst.status === "COMPLETED").length} completed · {active.analysts.filter((analyst) => analyst.status === "FAILED").length} failed</strong></div>
                {active.stale && <div className="stale-badge"><AlertTriangle size={15}/> Analysis may be outdated{active.staleReason ? ` · ${active.staleReason}` : ""}</div>}
            </section>
            <section className="analyst-grid">
                {active.analysts.map((analyst) => {
                    const findingCount = active.findings.filter((finding) =>
                        finding.analysts.includes(analyst.analyst) || finding.analyst === analyst.analyst,
                    ).length;
                    const outcome = analyst.status === "COMPLETED"
                        ? findingCount === 0 ? "Completed successfully · 0 findings" : `Completed successfully · ${findingCount} findings`
                        : analyst.status;
                    return <article className="analyst-card" key={analyst.analyst}>
                        <div><strong>{analyst.analyst.replaceAll("_", " ")}</strong><span>{outcome}</span></div>
                        {analyst.failureMessage && <p>{analyst.failureMessage}</p>}
                        {analyst.status === "FAILED" && <button className="text-button"
                            onClick={() => void action(() => retryAdversarialAnalyst(projectId, active.id, analyst.analyst), "Analyst retry started.")}>
                            <RotateCcw size={14}/> Retry analyst
                        </button>}
                    </article>;
                })}
            </section>
            <section className="finding-list">
                <header><div><h2>Findings</h2><p>{active.findings.length} findings · {pending.length} pending review</p></div></header>
                {active.findings.map((finding) => <article className={`finding-card finding-card--${finding.severity.toLowerCase()} finding-card--review-${finding.reviewStatus.toLowerCase()}`} key={finding.id}>
                    {decisionAnimation?.findingId === finding.id && <span className={`adversarial-review-animation adversarial-review-animation--${decisionAnimation.decision.toLowerCase()}`} aria-label={`Finding ${decisionAnimation.decision.toLowerCase()}`}>
                        {decisionAnimation.decision === "ACCEPTED" ? <Check size={17}/> : <X size={17}/>}
                    </span>}
                    <div className="finding-card__top">
                        <span className={`severity-pill severity-pill--${finding.severity.toLowerCase()}`}>{finding.severity} severity</span>
                        <span>{finding.analysts.join(", ") || finding.analyst.replaceAll("_", " ")}</span>
                        <span className={`finding-review-status finding-review-status--${finding.reviewStatus.toLowerCase()}`}>{finding.reviewStatus}</span>
                    </div>
                    <h3>{finding.title}</h3><p>{finding.failureScenario}</p>
                    <div className="finding-meta"><span>Likelihood: {finding.likelihood}</span><span>Confidence: {finding.confidence}</span><span>Priority: {finding.priority}</span></div>
                    {finding.suggestedMitigation && <p><strong>Suggested mitigation:</strong> {finding.suggestedMitigation}</p>}
                    {finding.reviewStatus !== "PENDING" && <section className={`finding-review-outcome finding-review-outcome--${finding.reviewStatus.toLowerCase()}`}>
                        <div className="finding-review-outcome__badges">
                            <span>ADVERSARIAL FINDING</span>
                            <strong>{finding.reviewStatus}</strong>
                        </div>
                        <p>{finding.reviewStatus === "ACCEPTED"
                            ? "Accepted for tracking; this decision does not change the Project Brief."
                            : finding.reviewStatus === "REJECTED"
                                ? "Rejected; this decision remains in review history and does not create a brief patch."
                                : "Addressed with a human-approved resolution recorded in the Project Brief."}</p>
                        {finding.resolution && <blockquote><strong>Resolution:</strong> {finding.resolution}</blockquote>}
                        {finding.evidence.slice(0, 1).map((excerpt, index) => <blockquote key={index}>
                            <strong>Supporting evidence:</strong> “{excerpt}”
                        </blockquote>)}
                        {finding.resolutionBriefVersionId && <span className="finding-review-outcome__version">Brief version reference: {finding.resolutionBriefVersionId}</span>}
                        <Link to={`/adversarial-graph?projectId=${projectId}&runId=${active.id}`}>Inspect review history and any approved patch</Link>
                    </section>}
                    {finding.evidence.length > 0 && <details><summary>Supporting context and analyst reasoning</summary>
                        {finding.evidence.map((item, index) => <blockquote key={index}>{item}</blockquote>)}
                        {finding.originalOutputs.map((item, index) => <p key={index}>{item}</p>)}
                    </details>}
                    {finding.reviewStatus === "PENDING" && <>
                        <label className="finding-review-response">Optional decision explanation — saved to graph history
                            <textarea value={responseDrafts[finding.id] ?? ""}
                                onChange={(event) => setResponseDrafts((current) => ({ ...current, [finding.id]: event.target.value }))}
                                maxLength={10000} rows={2} placeholder="Explain why this finding is accepted or rejected…" />
                        </label>
                        <div className="finding-actions">
                            <button className="secondary-button" onClick={() => void reviewFinding(finding.id, "ACCEPTED")}><Check size={15}/> Accept</button>
                            <button className="secondary-button" onClick={() => void reviewFinding(finding.id, "REJECTED")}><X size={15}/> Reject</button>
                        </div>
                    </>}
                    {finding.reviewStatus === "ACCEPTED" && canResolve && <div className="finding-actions">
                        <input aria-label={`Human approved resolution for ${finding.title}`} value={resolutions[finding.id] ?? ""}
                            onChange={(event) => setResolutionDrafts((current) => ({ ...current, [draftKey]: { ...resolutions, [finding.id]: event.target.value } }))}
                            placeholder="Human-approved resolution"/>
                        <span className="muted">Only saving a resolution creates a brief patch.</span>
                    </div>}
                    {["ACCEPTED", "REJECTED", "ADDRESSED"].includes(finding.reviewStatus) && role && <>
                        <label className="finding-review-response">Add a human response to this review — previous responses are preserved
                            <textarea value={responseDrafts[finding.id] ?? ""}
                                onChange={(event) => setResponseDrafts((current) => ({ ...current, [finding.id]: event.target.value }))}
                                maxLength={10000} rows={2} placeholder="Add context or a follow-up response…" />
                        </label>
                        <div className="finding-actions">
                            <button className="secondary-button" disabled={!responseDrafts[finding.id]?.trim()}
                                onClick={() => void action(
                                    () => reviewAdversarialFinding(projectId, active.id, finding.id,
                                        finding.reviewStatus as "ACCEPTED" | "REJECTED" | "ADDRESSED",
                                        responseDrafts[finding.id]?.trim(), true),
                                    "Response added to review history; no brief patch was created.",
                                ).then((succeeded) => {
                                    if (succeeded) setResponseDrafts((current) => ({ ...current, [finding.id]: "" }));
                                })}>Add response</button>
                        </div>
                    </>}
                    {finding.resolution && <p className="resolution-note"><CircleAlert size={15}/> Human resolution: {finding.resolution}
                        {finding.resolutionBriefVersionId && ` · brief version ${finding.resolutionBriefVersionId}`}</p>}
                </article>)}
                {Object.values(resolutions).some((item) => item.trim()) && canResolve && <div className="finding-actions">
                    <button className="primary-button" onClick={() => void action(
                        () => resolveAdversarialFindings(projectId, active.id, Object.entries(resolutions)
                            .filter(([, resolution]) => resolution.trim())
                            .map(([findingId, resolution]) => ({ findingId, resolution: resolution.trim() }))),
                        "Human-approved resolutions saved in one new brief version.",
                    )}><ShieldCheck size={16}/> Save {Object.values(resolutions).filter((item) => item.trim()).length} resolution(s) as one patch</button>
                </div>}
                {active.findings.length === 0 && <p className="muted">{active.status === "COMPLETED"
                    ? "Analysis completed successfully. No findings were returned."
                    : "No findings have been saved for this run; review analyst execution states above."}</p>}
            </section>
        </> : <div className="empty-state"><ShieldCheck size={26}/><h2>No analysis runs</h2>
            <p>Start an analysis to review risks against a snapshot of the project context.</p></div>}
    </section>;
}

export default AdversarialTestingPage;
