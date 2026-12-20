import { useEffect, useMemo, useState } from "react";
import {
    ArrowRight,
    FileText,
    History,
    LoaderCircle,
    Network,
    Plus,
    Radar,
    Trash2,
    TriangleAlert,
} from "lucide-react";
import { Link } from "react-router-dom";
import {
    getApiErrorMessage,
    deleteProject,
    getProjectDashboard,
} from "../services/projectApi";
import type { ProjectDashboardItem } from "../types/api";
import "./OverviewPage.css";

const EMPTY_PROJECTS: ProjectDashboardItem[] = [];

const modules = [
    {
        icon: FileText,
        title: "Project brief",
        description:
            "Analyze a request, edit requirements, and record client approvals.",
        path: "/brief",
        label: "Open briefs",
    },
    {
        icon: Network,
        title: "Requirement provenance",
        description:
            "Trace saved requirements back to their evidence and decisions.",
        path: "/graph",
        label: "Explore graph",
    },
    {
        icon: Radar,
        title: "Scope Drift Radar",
        description:
            "Compare a new client request with the approved project scope.",
        path: "/scope-drift",
        label: "Review scope",
    },
];

function OverviewPage() {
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
    }, []);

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
        const confirmed = window.confirm(
            `Delete "${project.name}" and all of its requirements, evidence, decisions, and brief history? This cannot be undone.`,
        );
        if (!confirmed) return;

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
                    <p className="eyebrow">YOUR PROJECT WORKSPACE</p>
                    <h1>Clarity before commitment.</h1>
                    <p className="welcome-description">
                        Keep client requests, approved scope, and open decisions
                        traceable in one place.
                    </p>
                </div>
                <Link className="overview-primary-button" to="/brief">
                    <Plus size={16} />
                    Create a brief
                </Link>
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
                        <strong>{loading ? "—" : metric.value}</strong>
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
                    <div className="overview-empty" role="status">
                        <LoaderCircle size={18} className="overview-spinner" />
                        Loading project data…
                    </div>
                ) : projects.length === 0 ? (
                    <div className="overview-empty">
                        <FileText size={22} />
                        <strong>No projects yet</strong>
                        <span>Start with a client request to create your first brief.</span>
                        <Link to="/brief">Create a brief <ArrowRight size={14} /></Link>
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
                                            Updated {new Date(project.updatedAt).toLocaleDateString()}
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
                                <button
                                    className="recent-project__delete"
                                    type="button"
                                    aria-label={`Delete ${project.name}`}
                                    title="Delete project"
                                    disabled={deletingProjectId !== null}
                                    onClick={() => void handleDeleteProject(project)}
                                >
                                    {deletingProjectId === project.id ? (
                                        <LoaderCircle
                                            size={16}
                                            className="overview-spinner"
                                        />
                                    ) : (
                                        <Trash2 size={16} />
                                    )}
                                </button>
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
                            <span className="module-icon"><Icon size={19} /></span>
                            <h3>{title}</h3>
                            <p>{description}</p>
                            <span className="module-footer">
                                {label}
                                <ArrowRight size={15} />
                            </span>
                        </Link>
                    ))}
                </div>
            </section>
        </div>
    );
}

export default OverviewPage;
