import { useEffect, useMemo, useState } from "react";
import {
    AlertCircle,
    ArrowDownRight,
    Clock3,
    History,
} from "lucide-react";
import { useSearchParams } from "react-router-dom";
import {
    getApiErrorMessage,
    getProjectVersion,
    getProjectVersions,
    getProjects,
} from "../services/projectApi";
import Skeleton from "../components/ui/Skeleton";
import ProjectSelector from "../components/ui/ProjectSelector";
import { useRefetchOnFocus } from "../hooks/useRefetchOnFocus";
import type {
    BriefSnapshot,
    BriefVersionResponse,
    BriefVersionSummary,
    ProjectSummary,
    SnapshotClarification,
    SnapshotDecision,
    SnapshotRequirement,
} from "../types/api";
import { apiDateTimeValue, formatIstDateTime } from "../utils/dateTime";
import "./BriefHistoryPage.css";

const EMPTY_PROJECTS: ProjectSummary[] = [];

interface VersionChange {
    label: string;
    description: string;
}

function compareSnapshots(
    before: BriefSnapshot,
    after: BriefSnapshot,
): VersionChange[] {
    const changes: VersionChange[] = [];
    const beforeRequirements = new Map(
        (before.requirements ?? []).map((item) => [item.id, item]),
    );
    const afterRequirements = new Map(
        (after.requirements ?? []).map((item) => [item.id, item]),
    );

    for (const [id, current] of afterRequirements) {
        const previous = beforeRequirements.get(id);
        if (!previous) {
            changes.push({
                label: "Requirement added",
                description: current.title,
            });
        } else if (
            previous.title !== current.title
            || previous.description !== current.description
            || previous.status !== current.status
            || previous.approvalStatus !== current.approvalStatus
            || previous.active !== current.active
            || previous.approvedTitle !== current.approvedTitle
        ) {
            changes.push({
                label: "Requirement updated",
                description: `${previous.title} changed to ${current.title}; approval changed from ${previous.approvalStatus} to ${current.approvalStatus}`,
            });
        }
    }
    for (const [id, previous] of beforeRequirements) {
        if (!afterRequirements.has(id)) {
            changes.push({
                label: "Requirement removed",
                description: previous.title,
            });
        }

        const beforeScopeChanges = new Map(
            (before.scopeChanges ?? []).map((item) => [item.id, item]),
        );
        for (const current of after.scopeChanges ?? []) {
            const previous = beforeScopeChanges.get(current.id);
            if (!previous) {
                changes.push({
                    label: current.changeType === "REMOVED"
                        ? "Removal proposal added" : "Scope proposal added",
                    description: `${current.title}, ${current.reviewStatus}`,
                });
            } else if (
                previous.reviewStatus !== current.reviewStatus
                || previous.requirementReviewStatus !== current.requirementReviewStatus
                || previous.removalReviewStatus !== current.removalReviewStatus
            ) {
                changes.push({
                    label: "Scope proposal decision",
                    description: `${current.title}; review changed from ${previous.reviewStatus} to ${current.reviewStatus}${previous.removalReviewStatus !== current.removalReviewStatus ? `; removal review changed from ${previous.removalReviewStatus ?? "—"} to ${current.removalReviewStatus ?? "—"}` : ""}`,
                });
            }
        }
    }

    const beforeClarifications = new Map(
        (before.clarifications ?? []).map((item) => [item.id, item]),
    );
    const afterClarifications = new Map(
        (after.clarifications ?? []).map((item) => [item.id, item]),
    );
    for (const [id, current] of afterClarifications) {
        const previous = beforeClarifications.get(id);
        if (!previous) {
            changes.push({
                label: "Clarification added",
                description: current.question,
            });
        } else if (
            previous.answer !== current.answer
            || previous.status !== current.status
        ) {
            changes.push({
                label: "Clarification updated",
                description: `${current.question}; status changed from ${previous.status} to ${current.status}`,
            });
        }
    }
    for (const [id, previous] of beforeClarifications) {
        if (!afterClarifications.has(id)) {
            changes.push({
                label: "Clarification removed",
                description: previous.question,
            });
        }
    }

    const beforeDecisions = new Map(
        (before.decisions ?? []).map((item) => [item.id, item]),
    );
    for (const current of after.decisions ?? []) {
        const previous = beforeDecisions.get(current.id);
        if (!previous) {
            changes.push({
                label: "Decision recorded",
                description: `${current.decisionText}, ${current.approvalStatus}`,
            });
        } else if (previous.approvalStatus !== current.approvalStatus) {
            changes.push({
                label: "Decision approval changed",
                description: `${current.decisionText}; approval changed from ${previous.approvalStatus} to ${current.approvalStatus}`,
            });
        }
    }

    const previousAdversarialPatch = before.adversarialPatch;
    const currentAdversarialPatch = after.adversarialPatch;
    if (currentAdversarialPatch != null
            && JSON.stringify(previousAdversarialPatch) !== JSON.stringify(currentAdversarialPatch)) {
        const patch = typeof currentAdversarialPatch === "object"
                && currentAdversarialPatch !== null
                && !Array.isArray(currentAdversarialPatch)
            ? currentAdversarialPatch as Record<string, unknown>
            : {};
        const findingTitle = typeof patch.findingTitle === "string"
            ? patch.findingTitle
            : "Adversarial finding";
        const text = typeof patch.text === "string" && patch.text.trim()
            ? `: ${patch.text}`
            : "";

        if (patch.patchType === "ADVERSARIAL_REVIEW_EVENT") {
            if (patch.eventType === "RESPONSE") {
                changes.push({
                    label: "Human response added",
                    description: `${findingTitle}${text}`,
                });
            } else {
                const status = typeof patch.status === "string"
                    ? patch.status.toLowerCase().replaceAll("_", " ")
                    : "reviewed";
                changes.push({
                    label: "Adversarial decision recorded",
                    description: `${status.charAt(0).toUpperCase()}${status.slice(1)} · ${findingTitle}${text}`,
                });
            }
        } else {
            changes.push({
                label: "Adversarial resolution committed",
                description: typeof patch.patchType === "string"
                    ? patch.patchType.replaceAll("_", " ").toLowerCase()
                    : "Approved brief change",
            });
        }
    }
    return changes;
}

function BriefHistoryPage() {
    const refreshVersion = useRefetchOnFocus();
    const [searchParams, setSearchParams] = useSearchParams();
    const projectId = searchParams.get("projectId") ?? "";
    const requestedVersionNumber = searchParams.get("versionNumber");
    const [projects, setProjects] = useState<ProjectSummary[]>(EMPTY_PROJECTS);
    const [versions, setVersions] = useState<BriefVersionSummary[]>([]);
    const [versionsProjectId, setVersionsProjectId] = useState("");
    const [selectedVersionNumber, setSelectedVersionNumber] =
        useState<number | null>(null);
    const [currentVersion, setCurrentVersion] =
        useState<BriefVersionResponse | null>(null);
    const [previousVersion, setPreviousVersion] =
        useState<BriefVersionResponse | null>(null);
    const [projectsLoading, setProjectsLoading] = useState(true);
    const [versionsLoading, setVersionsLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        let active = true;
        getProjects()
            .then((result) => {
                if (!active) return;
                setProjects(result);
                setSearchParams((current) => {
                    if (current.get("projectId") || !result[0]) return current;
                    const next = new URLSearchParams(current);
                    next.set("projectId", result[0].id);
                    return next;
                }, { replace: true });
                if (result.length === 0) setVersionsLoading(false);
            })
            .catch((loadError: unknown) => {
                if (active) {
                    setError(getApiErrorMessage(loadError));
                    setVersionsLoading(false);
                }
            })
            .finally(() => {
                if (active) setProjectsLoading(false);
            });
        return () => {
            active = false;
        };
    }, [refreshVersion, setSearchParams]);

    useEffect(() => {
        if (!projectId) {
            setVersionsProjectId("");
            setVersions([]);
            setSelectedVersionNumber(null);
            setCurrentVersion(null);
            setPreviousVersion(null);
            setVersionsLoading(false);
            return;
        }
        let active = true;
        getProjectVersions(projectId)
            .then((result) => {
                if (!active) return;
                setVersionsProjectId(projectId);
                setVersions(result);
                const requested = Number(requestedVersionNumber);
                const requestedExists = Number.isInteger(requested)
                    && result.some((version) => version.versionNumber === requested);
                setSelectedVersionNumber(requestedExists
                    ? requested : result[0]?.versionNumber ?? null);
                if (result.length === 0) setVersionsLoading(false);
            })
            .catch((loadError: unknown) => {
                if (active) {
                    setError(getApiErrorMessage(loadError));
                    setVersionsProjectId(projectId);
                    setVersions([]);
                    setSelectedVersionNumber(null);
                    setVersionsLoading(false);
                }
            });
        return () => {
            active = false;
        };
    }, [projectId, refreshVersion, requestedVersionNumber]);

    useEffect(() => {
        if (!projectId
                || versionsProjectId !== projectId
                || selectedVersionNumber === null) return;
        let active = true;
        const previousSummary = versions.find(
            (version) => version.versionNumber === selectedVersionNumber - 1,
        );
        Promise.all([
            getProjectVersion(projectId, selectedVersionNumber),
            previousSummary
                ? getProjectVersion(projectId, previousSummary.versionNumber)
                : Promise.resolve(null),
        ])
            .then(([current, previous]) => {
                if (!active) return;
                setCurrentVersion(current);
                setPreviousVersion(previous);
            })
            .catch((loadError: unknown) => {
                if (active) setError(getApiErrorMessage(loadError));
            })
            .finally(() => {
                if (active) setVersionsLoading(false);
            });
        return () => {
            active = false;
        };
    }, [projectId, refreshVersion, selectedVersionNumber, versions, versionsProjectId]);

    const selectedSummary = useMemo(
        () => versions.find(
            (version) => version.versionNumber === selectedVersionNumber,
        ) ?? null,
        [selectedVersionNumber, versions],
    );
    const changes = useMemo(
        () => previousVersion && currentVersion
            ? compareSnapshots(
                previousVersion.snapshot,
                currentVersion.snapshot,
            )
            : [],
        [currentVersion, previousVersion],
    );
    const selectedProject = projects.find((project) => project.id === projectId);

    function selectProject(nextProjectId: string) {
        setVersionsLoading(Boolean(nextProjectId));
        setError(null);
        setVersions([]);
        setVersionsProjectId("");
        setSelectedVersionNumber(null);
        setCurrentVersion(null);
        setPreviousVersion(null);
        setSearchParams(nextProjectId
            ? { projectId: nextProjectId }
            : {});
    }

    function renderRequirement(requirement: SnapshotRequirement) {
        return (
            <li key={requirement.id} className="history-snapshot-row">
                <span className={`history-classification history-classification--${requirement.status.toLowerCase()}`}>
                    {requirement.status}
                </span>
                <span className="history-snapshot-row__content">
                    <strong>{requirement.title}</strong>
                    {requirement.description && <small className="type-body">{requirement.description}</small>}
                </span>
                <span className={`history-approval history-approval--${requirement.approvalStatus.toLowerCase()}`}>
                    {requirement.approvalStatus}
                </span>
            </li>
        );
    }

    function renderClarification(clarification: SnapshotClarification) {
        return (
            <li key={clarification.id} className="history-detail-row">
                <span className={`history-status history-status--${clarification.status.toLowerCase()}`}>
                    {clarification.status}
                </span>
                <span>
                    <strong>{clarification.question}</strong>
                    {clarification.answer && <small>Answer: {clarification.answer}</small>}
                </span>
            </li>
        );
    }

    function renderDecision(decision: SnapshotDecision) {
        return (
            <li key={decision.id} className="history-detail-row">
                <span className={`history-approval history-approval--${decision.approvalStatus.toLowerCase()}`}>
                    {decision.approvalStatus}
                </span>
                <strong>{decision.decisionText}</strong>
            </li>
        );
    }

    return (
        <div className="brief-history-page">
            <header className="history-page-header">
                <div>
                    <h1>Brief history</h1>
                    <p className="type-lead">Review saved brief versions and compare how scope decisions changed over time.</p>
                </div>
                <ProjectSelector
                    className="history-project-picker"
                    label="Project"
                    options={projects}
                    value={projectId}
                    includePlaceholder
                    onChange={selectProject}
                    disabled={projectsLoading}
                />
            </header>

            {error && (
                <div className="history-alert" role="alert">
                    <AlertCircle size={16} /><span>{error}</span>
                </div>
            )}

            {projectsLoading || versionsLoading
                || (!error && projectId && versionsProjectId !== projectId) ? (
                <div className="history-loading-skeleton" role="status" aria-label="Loading version history">
                    <Skeleton width="32%" height={17} />
                    <Skeleton width="62%" height={11} />
                    <div className="history-loading-skeleton__content">
                        <Skeleton width="100%" height={58} />
                        <Skeleton width="100%" height={230} />
                    </div>
                </div>
            ) : !projectId || !selectedProject ? (
                <div className="history-empty">
                    <History size={22} />
                    <strong>No project selected</strong>
                    <span>Create or select a project to view its saved brief versions.</span>
                </div>
            ) : versions.length === 0 ? (
                <div className="history-empty">
                    <Clock3 size={22} />
                    <strong>No saved versions</strong>
                    <span>This project does not have a brief snapshot yet.</span>
                </div>
            ) : (
                <div className="history-workspace">
                    <aside className="history-version-list">
                        <div className="history-version-list__heading">
                            <strong>{selectedProject.name}</strong>
                            <span>{versions.length} version{versions.length === 1 ? "" : "s"}</span>
                        </div>
                        {versions.map((version) => (
                            <button
                                className={`history-version-item ${selectedVersionNumber === version.versionNumber ? "history-version-item--active" : ""}`}
                                key={version.id}
                                onClick={() => {
                                    setVersionsLoading(true);
                                    setSelectedVersionNumber(version.versionNumber);
                                    setCurrentVersion(null);
                                    setPreviousVersion(null);
                                    setSearchParams((current) => {
                                        const next = new URLSearchParams(current);
                                        next.set("versionNumber", String(version.versionNumber));
                                        return next;
                                    });
                                }}
                            >
                                <span className="history-version-item__number">
                                    v{version.versionLabel}
                                </span>
                                <span className="history-version-item__details">
                                    <strong>{version.changeSummary ?? "Brief snapshot"}</strong>
                                    <time dateTime={apiDateTimeValue(version.createdAt)}>
                                        {formatIstDateTime(version.createdAt)}
                                    </time>
                                </span>
                            </button>
                        ))}
                    </aside>

                    <main className="history-version-detail">
                        {versionsLoading ? (
                            <div className="history-loading-skeleton" role="status" aria-label="Loading selected version">
                                <Skeleton width="52%" height={16} />
                                <Skeleton width="88%" height={11} />
                                <Skeleton width="100%" height={130} />
                                <Skeleton width="100%" height={210} />
                            </div>
                        ) : !currentVersion ? (
                            <p className="history-no-change">
                                The selected version could not be loaded.
                            </p>
                        ) : (
                            <>
                                <div className="history-detail-header">
                                    <div>
                                        <p className="history-version-label">Version {currentVersion.versionLabel}</p>
                                        <h2>{currentVersion.snapshot.projectOverview
                                            ?? currentVersion.snapshot.projectName
                                            ?? selectedProject.name}</h2>
                                        <p className="type-body">
                                            {currentVersion.changeSummary ?? "Saved project brief snapshot"}
                                        </p>
                                    </div>
                                    <time dateTime={apiDateTimeValue(currentVersion.createdAt)}>
                                        {formatIstDateTime(currentVersion.createdAt)}
                                    </time>
                                </div>

                                <section className="history-change-section">
                                    <h3>
                                        <ArrowDownRight size={15} />
                                        {previousVersion
                                            ? `Changes since v${previousVersion.versionLabel}`
                                            : "Initial snapshot"}
                                    </h3>
                                    {previousVersion ? (
                                        changes.length > 0 ? (
                                            <ul className="history-change-list">
                                                {changes.map((change, index) => (
                                                    <li key={`${change.label}-${index}`}>
                                                        <span>{change.label}</span>
                                                        <strong>{change.description}</strong>
                                                    </li>
                                                ))}
                                            </ul>
                                        ) : (
                                            <p className="history-no-change">
                                                Snapshot content is unchanged from the previous version.
                                            </p>
                                        )
                                    ) : (
                                        <p className="history-no-change">
                                            This is the first saved snapshot for this project.
                                        </p>
                                    )}
                                </section>

                                <section className="history-snapshot-section">
                                    <div className="history-section-heading">
                                        <h3>Requirements</h3>
                                        <span>{currentVersion.snapshot.requirements?.length ?? 0}</span>
                                    </div>
                                    {currentVersion.snapshot.requirements?.length ? (
                                        <ul className="history-snapshot-list">
                                            {currentVersion.snapshot.requirements.map(renderRequirement)}
                                        </ul>
                                    ) : <p className="history-no-change">No requirements in this snapshot.</p>}
                                </section>

                                {currentVersion.snapshot.adversarialPatch != null && (
                                    <section className="history-snapshot-section">
                                        <div className="history-section-heading">
                                            <h3>Adversarial activity</h3>
                                        </div>
                                        <pre className="history-adversarial-patch">
                                            {typeof currentVersion.snapshot.adversarialPatch === "string"
                                                ? currentVersion.snapshot.adversarialPatch
                                                : JSON.stringify(currentVersion.snapshot.adversarialPatch, null, 2)}
                                        </pre>
                                    </section>
                                )}

                                <section className="history-snapshot-section">
                                    <div className="history-section-heading">
                                        <h3>Clarifications</h3>
                                        <span>{currentVersion.snapshot.clarifications?.length ?? 0}</span>
                                    </div>
                                    {currentVersion.snapshot.clarifications?.length ? (
                                        <ul className="history-detail-list">
                                            {currentVersion.snapshot.clarifications.map(renderClarification)}
                                        </ul>
                                    ) : <p className="history-no-change">No clarifications in this snapshot.</p>}
                                </section>

                                {(currentVersion.snapshot.decisions?.length ?? 0) > 0 && (
                                    <section className="history-snapshot-section">
                                        <div className="history-section-heading">
                                            <h3>Decisions</h3>
                                            <span>{currentVersion.snapshot.decisions?.length}</span>
                                        </div>
                                        <ul className="history-detail-list">
                                            {currentVersion.snapshot.decisions?.map(renderDecision)}
                                        </ul>
                                    </section>
                                )}
                                {selectedSummary?.changeSummary && (
                                    <p className="history-audit-note">
                                        Version saved because: {selectedSummary.changeSummary}
                                    </p>
                                )}
                            </>
                        )}
                    </main>
                </div>
            )}
        </div>
    );
}

export default BriefHistoryPage;
