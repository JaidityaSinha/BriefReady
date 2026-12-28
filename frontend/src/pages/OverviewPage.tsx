import { useEffect, useMemo, useState } from "react";
import {
    FileText,
    History,
    Plus,
    TriangleAlert,
} from "lucide-react";
import {
    CompassTool,
    FileText as PhosphorFileText,
    Graph,
} from "@phosphor-icons/react";
import { Link } from "react-router-dom";
import HoldToConfirmButton from "../components/ui/HoldToConfirmButton";
import Magnetic from "../components/ui/Magnetic";
import Skeleton from "../components/ui/Skeleton";
import {
    getApiErrorMessage,
    deleteProject,
    getProjectDashboard,
} from "../services/projectApi";
import type { ProjectDashboardItem } from "../types/api";
import { formatIstDate } from "../utils/dateTime";
import { useRefetchOnFocus } from "../hooks/useRefetchOnFocus";
import "./OverviewPage.css";

const EMPTY_PROJECTS: ProjectDashboardItem[] = [];

const HERO_TITLE = "Clarity before commitment.";

const modules = [
    {
        icon: PhosphorFileText,
        title: "Project brief",
        description:
            "Analyze a request, edit requirements, and record client approvals.",
        path: "/brief",
        label: "Open briefs",
    },
    {
        icon: Graph,
        title: "Requirement provenance",
        description:
            "Trace saved requirements back to their evidence and decisions.",
        path: "/graph",
        label: "Explore graph",
    },
    {
        icon: CompassTool,
        title: "Scope Drift Radar",
        description:
            "Compare a new client request with the approved project scope.",
        path: "/scope-drift",
        label: "Review scope",
    },
];

function OverviewPage() {
    const refreshVersion = useRefetchOnFocus();
    const [projects, setProjects] =
        useState<ProjectDashboardItem[]>(EMPTY_PROJECTS);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);
    const [deletingProjectId, setDeletingProjectId] = useState<string | null>(
        null,
    );

    useEffect(() => {
        let active = true;
        getProjectDashboard()
            .then((result) => {
                if (active) setProjects(result);
            })
            .catch((loadError: unknown) => {
                if (active) setError(getApiErrorMessage(loadError));
            })
            .finally(() => {
                if (active) setLoading(false);
            });
        return () => {
            active = false;
        };
    }, [refreshVersion]);

    const totals = useMemo(() => projects.reduce(
        (sum, project) => ({
            requirements: sum.requirements + project.requirementCount,
            approvals: sum.approvals + project.pendingApprovalCount,
            clarifications: sum.clarifications + project.openClarificationCount,
            scopeChanges: sum.scopeChanges + project.pendingScopeChangeCount,
        }),
        { requirements: 0, approvals: 0, clarifications: 0, scopeChanges: 0 },
    ), [projects]);

    const metrics = [
        { label: "Requirements", value: totals.requirements },
        { label: "Pending approvals", value: totals.approvals },
        { label: "Open clarifications", value: totals.clarifications },
        { label: "Scope alerts", value: totals.scopeChanges },
    ];

    async function handleDeleteProject(project: ProjectDashboardItem) {
        setError(null);
        setDeletingProjectId(project.id);
        try {
            await deleteProject(project.id);
            setProjects((current) =>
                current.filter((item) => item.id !== project.id),
            );
        } catch (deleteError: unknown) {
            setError(getApiErrorMessage(
                deleteError,
                "The project could not be deleted. Try again.",
            ));
        } finally {
            setDeletingProjectId(null);
        }
    }

    return (
        <div className="overview-page">
            <section className="welcome-section">
                <div>
                    <h1 aria-label={HERO_TITLE}>
                        {[...HERO_TITLE].map((ch, i) => (
                            <span
                                key={i}
                                className="letter"
                                style={{ "--i": i } as React.CSSProperties}
                                aria-hidden="true"
                            >
                                {ch}
                            </span>
                        ))}
                    </h1>
                    <p className="welcome-description type-lead">
                        Keep client requests, approved scope, and open decisions
                        traceable in one place.
                    </p>
                </div>
                <Magnetic>
                    <Link className="overview-primary-button" to="/brief">
                        <Plus size={16} />
                        Create a brief
                    </Link>
                </Magnetic>
            </section>

            {error && (
                <div className="overview-alert" role="alert">
                    <TriangleAlert size={16} />
                    <span>{error}</span>
                </div>
            )}

            <section className="overview-metrics" aria-label="Workspace summary">
                {metrics.map((metric) => (
                    <article className="overview-metric" key={metric.label}>
                        <span>{metric.label}</span>
                        <strong>
                            {loading
                                ? <Skeleton width={34} height={23} />
                                : metric.value}
                        </strong>
                    </article>
                ))}
            </section>

            <section className="overview-section">
                <div className="overview-section-heading">
                    <div>
                        <h2>Recent projects</h2>
                        <p>Project activity and items that need your attention.</p>
                    </div>
                    <Link to="/history" className="overview-text-link">
                        <History size={15} />
                        Brief history
                    </Link>
                </div>

                {loading ? (
                    <div className="recent-project-list" role="status" aria-label="Loading projects">
                        {[0, 1, 2].map((item) => (
                            <div className="recent-project recent-project--skeleton" key={item}>
                                <span className="recent-project__skeleton-main">
                                    <Skeleton width={34} height={34} />
                                    <span>
                                        <Skeleton width={150} height={12} />
                                        <Skeleton width={90} height={9} />
                                    </span>
                                </span>
                                <Skeleton className="recent-project__skeleton-count" width={120} height={10} />
                            </div>
                        ))}
                    </div>
                ) : projects.length === 0 ? (
                    <div className="overview-empty">
                        <FileText size={22} />
                        <strong>No projects yet</strong>
                        <span>Start with a client request to create your first brief.</span>
                        <Link to="/brief">Create a brief</Link>
                    </div>
                ) : (
                    <div className="recent-project-list">
                        {projects.slice(0, 6).map((project) => (
                            <article className="recent-project" key={project.id}>
                                <Link
                                    className="recent-project__main"
                                    to={`/brief?projectId=${project.id}`}
                                >
                                    <span className="recent-project__icon">
                                        <FileText size={17} />
                                    </span>
                                    <span className="recent-project__name">
                                        <strong>{project.name}</strong>
                                        <small>
                                            Updated {formatIstDate(project.updatedAt)}
                                        </small>
                                    </span>
                                </Link>
                                <div className="recent-project__counts">
                                    <span>{project.requirementCount} requirements</span>
                                    {project.pendingApprovalCount > 0 && (
                                        <span className="project-attention">
                                            {project.pendingApprovalCount} approvals
                                        </span>
                                    )}
                                    {project.openClarificationCount > 0 && (
                                        <span className="project-attention">
                                            {project.openClarificationCount} questions
                                        </span>
                                    )}
                                    {project.pendingScopeChangeCount > 0 && (
                                        <Link
                                            className="project-scope-alert"
                                            to={`/scope-drift?projectId=${project.id}`}
                                        >
                                            {project.pendingScopeChangeCount} scope alerts
                                        </Link>
                                    )}
                                </div>
                                <Link
                                    className="recent-project__history"
                                    to={`/history?projectId=${project.id}`}
                                    aria-label={`View ${project.name} history`}
                                    title="View brief history"
                                >
                                    <History size={16} />
                                </Link>
                                <HoldToConfirmButton
                                    className="recent-project__delete"
                                    onConfirm={() => handleDeleteProject(project)}
                                    busy={deletingProjectId === project.id}
                                    disabled={deletingProjectId !== null}
                                    itemName={project.name}
                                />
                            </article>
                        ))}
                    </div>
                )}
            </section>

            <section className="overview-section modules-section">
                <div className="overview-section-heading">
                    <div>
                        <h2>Workspace tools</h2>
                        <p>Keep requirements, evidence, and scope aligned.</p>
                    </div>
                </div>
                <div className="module-grid">
                    {modules.map(({ icon: Icon, title, description, path, label }) => (
                        <Link className="module-card" to={path} key={title}>
                            <span className="module-icon">
                                <Icon size={20} weight="duotone" />
                            </span>
                            <h3>{title}</h3>
                            <p className="type-body">{description}</p>
                            <span className="module-footer">{label}</span>
                        </Link>
                    ))}
                </div>
            </section>
        </div>
    );
}

export default OverviewPage;