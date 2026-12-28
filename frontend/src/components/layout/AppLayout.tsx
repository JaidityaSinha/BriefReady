import {
    useEffect,
    useLayoutEffect,
    useRef,
    useState,
    type MouseEvent,
    type PointerEvent as ReactPointerEvent,
} from "react";
import {
    ChevronDown,
    LayoutDashboard,
    Network,
    FileText,
    History,
    Search,
    Plus,
    Info,
    PanelLeftClose,
    PanelLeftOpen,
    Users,
    Crown,
    LogOut,
    Shield,
} from "lucide-react";
import { MoonStars, Sun } from "@phosphor-icons/react";
import { createPortal } from "react-dom";
import { Link, NavLink, Outlet, useNavigate, useSearchParams } from "react-router-dom";
import { useAuth } from "../../contexts/useAuth";
import { getProjects, getTeamMembers } from "../../services/projectApi";
import type { ProjectSummary, TeamMember } from "../../types/api";
import AnimalAvatar from "../ui/AnimalAvatar";
import { getAnimalAvatarAssignments } from "../ui/animalAvatarAssignments";
import Magnetic from "../ui/Magnetic";
import Skeleton from "../ui/Skeleton";
import "./AppLayout.css";

const intelligence = [
    { label: "Project Brief", path: "/brief", icon: FileText },
    { label: "Provenance Graph", path: "/graph", icon: Network },
    { label: "Scope Drift", path: "/scope-drift", icon: Search },
    { label: "Adversarial Testing", path: "/adversarial-testing", icon: Shield },
    { label: "Adversarial Graph", path: "/adversarial-graph", icon: Network },
];

const navigation = [
    { label: "Overview", shortLabel: "O", path: "/", id: "overview" },
    { label: "Intelligence", shortLabel: "I", path: "/brief", id: "intelligence" },
    { label: "Brief History", shortLabel: "BH", path: "/history", id: "history" },
];

interface NavigationFlight {
    id: string;
    label: string;
    left: number;
    top: number;
}

const navigationFlightDuration = 1250;
const brandAnimationDuration = 1800;
const projectRoleLabels: Record<TeamMember["role"], string> = {
    OWNER: "Owner",
    PROJECT_MANAGER: "Project Manager",
    DEVELOPER: "Developer",
    VIEWER: "Viewer",
};

function AppLayout() {
    const { logout, user } = useAuth();
    const navigate = useNavigate();
    const [params, setParams] = useSearchParams();
    const navigationRef = useRef<HTMLElement>(null);
    const topNavigationRef = useRef<HTMLElement>(null);
    const navigationFlightRef = useRef<HTMLDivElement>(null);
    const cursorGlowRef = useRef<HTMLSpanElement>(null);
    const teamAvatarRegionRef = useRef<HTMLDivElement>(null);
    const teamPreviewRef = useRef<HTMLDivElement>(null);
    const teamPreviewCloseTimer = useRef<number | null>(null);
    const teamPreviewUnmountTimer = useRef<number | null>(null);
    const refreshTeamMembersRef = useRef<() => void>(() => undefined);
    const [theme, setTheme] = useState<"light" | "dark">(() =>
        document.documentElement.dataset.theme === "dark" ? "dark" : "light",
    );
    const [projects, setProjects] = useState<ProjectSummary[]>([]);
    const [teamSnapshot, setTeamSnapshot] = useState<{
        projectId: string;
        members: TeamMember[];
    } | null>(null);
    const [intelligenceOpen, setIntelligenceOpen] = useState(true);
    const [topIntelligenceOpen, setTopIntelligenceOpen] = useState(false);
    const projectParam = params.get("projectId") ?? "";
    const projectId = projectParam || projects[0]?.id || "";
    const members = teamSnapshot?.projectId === projectId ? teamSnapshot.members : [];
    const animalAvatarAssignments = getAnimalAvatarAssignments(members.map((member) => member.userId));
    const membersLoading = Boolean(projectId && teamSnapshot?.projectId !== projectId);
    const [sidebarCollapsed, setSidebarCollapsed] = useState(false);
    const [compactNavExpanded, setCompactNavExpanded] = useState(true);
    const [flyingInitials, setFlyingInitials] = useState<NavigationFlight[]>([]);
    const [brandAnimating, setBrandAnimating] = useState(
        () => !window.matchMedia("(prefers-reduced-motion: reduce)").matches,
    );
    const [teamPreviewOpen, setTeamPreviewOpen] = useState(false);
    const [teamPreviewMounted, setTeamPreviewMounted] = useState(false);
    const [teamPreviewProjectId, setTeamPreviewProjectId] = useState("");
    const [teamPreviewPosition, setTeamPreviewPosition] = useState<{ top: number; left: number } | null>(null);
    const isTeamPreviewOpen = teamPreviewOpen && teamPreviewProjectId === projectId;

    function clearTeamPreviewTimers() {
        if (teamPreviewCloseTimer.current !== null) {
            window.clearTimeout(teamPreviewCloseTimer.current);
            teamPreviewCloseTimer.current = null;
        }
        if (teamPreviewUnmountTimer.current !== null) {
            window.clearTimeout(teamPreviewUnmountTimer.current);
            teamPreviewUnmountTimer.current = null;
        }
    }

    function openTeamPreview() {
        clearTeamPreviewTimers();
        if (!isTeamPreviewOpen) refreshTeamMembersRef.current();
        setTeamPreviewProjectId(projectId);
        setTeamPreviewMounted(true);
        setTeamPreviewOpen(true);
    }

    function closeTeamPreview() {
        if (teamPreviewCloseTimer.current !== null) {
            window.clearTimeout(teamPreviewCloseTimer.current);
            teamPreviewCloseTimer.current = null;
        }
        setTeamPreviewOpen(false);
        if (teamPreviewUnmountTimer.current !== null) {
            window.clearTimeout(teamPreviewUnmountTimer.current);
        }
        teamPreviewUnmountTimer.current = window.setTimeout(() => {
            setTeamPreviewMounted(false);
            setTeamPreviewPosition(null);
            teamPreviewUnmountTimer.current = null;
        }, 160);
    }

    function scheduleTeamPreviewClose() {
        if (teamPreviewCloseTimer.current !== null) {
            window.clearTimeout(teamPreviewCloseTimer.current);
        }
        teamPreviewCloseTimer.current = window.setTimeout(() => {
            teamPreviewCloseTimer.current = null;
            closeTeamPreview();
        }, 140);
    }

    function moveCursorGlow(event: ReactPointerEvent<HTMLDivElement>) {
        if (event.pointerType !== "mouse") return;
        const glow = cursorGlowRef.current;
        if (!glow) return;

        glow.style.left = `${event.clientX}px`;
        glow.style.top = `${event.clientY}px`;
        glow.classList.add("cursor-glow--visible");
    }

    function hideCursorGlow() {
        cursorGlowRef.current?.classList.remove("cursor-glow--visible");
    }

    useEffect(() => {
        document.documentElement.dataset.theme = theme;
        try {
            window.localStorage.setItem("briefready-theme", theme);
        } catch (error) {
            console.warn("Could not save the color theme preference.", error);
        }
    }, [theme]);

    useEffect(() => {
        let active = true;
        let requestId = 0;
        const refreshProjects = () => {
            const currentRequestId = ++requestId;
            getProjects().then((items) => {
                if (!active || currentRequestId !== requestId) return;
                setProjects(items);
                const selectedProjectExists = items.some((item) => item.id === projectParam);
                if (projectParam && !selectedProjectExists) {
                    setParams((current) => {
                        const next = new URLSearchParams(current);
                        if (items[0]) next.set("projectId", items[0].id);
                        else next.delete("projectId");
                        return next;
                    }, { replace: true });
                } else if (!projectParam && items[0]) {
                    setParams((current) => {
                        const next = new URLSearchParams(current);
                        next.set("projectId", items[0].id);
                        return next;
                    }, { replace: true });
                }
            }).catch(() => undefined);
        };
        const refreshWhenVisible = () => {
            if (document.visibilityState === "visible") refreshProjects();
        };
        refreshProjects();
        window.addEventListener("focus", refreshProjects);
        window.addEventListener("briefready:projects-changed", refreshProjects);
        document.addEventListener("visibilitychange", refreshWhenVisible);
        return () => {
            active = false;
            window.removeEventListener("focus", refreshProjects);
            window.removeEventListener("briefready:projects-changed", refreshProjects);
            document.removeEventListener("visibilitychange", refreshWhenVisible);
        };
    }, [projectParam, setParams]);

    useEffect(() => {
        if (!projectId) return;
        let active = true;
        let requestId = 0;
        const refreshMembers = () => {
            const currentRequestId = ++requestId;
            getTeamMembers(projectId)
                .then((items) => {
                    if (active && currentRequestId === requestId) {
                        setTeamSnapshot({ projectId, members: items });
                    }
                })
                .catch(() => {
                    if (active && currentRequestId === requestId) {
                        setTeamSnapshot({ projectId, members: [] });
                    }
                });
        };
        const refreshWhenVisible = () => {
            if (document.visibilityState === "visible") refreshMembers();
        };
        refreshTeamMembersRef.current = refreshMembers;
        refreshMembers();
        window.addEventListener("focus", refreshMembers);
        window.addEventListener("briefready:projects-changed", refreshMembers);
        window.addEventListener("briefready:team-changed", refreshMembers);
        document.addEventListener("visibilitychange", refreshWhenVisible);
        return () => {
            active = false;
            if (refreshTeamMembersRef.current === refreshMembers) {
                refreshTeamMembersRef.current = () => undefined;
            }
            window.removeEventListener("focus", refreshMembers);
            window.removeEventListener("briefready:projects-changed", refreshMembers);
            window.removeEventListener("briefready:team-changed", refreshMembers);
            document.removeEventListener("visibilitychange", refreshWhenVisible);
        };
    }, [projectId]);

    useEffect(() => () => clearTeamPreviewTimers(), []);

    useLayoutEffect(() => {
        if (!teamPreviewMounted || teamPreviewProjectId !== projectId) return;
        const anchor = teamAvatarRegionRef.current;
        if (!anchor) return;

        const updatePosition = () => {
            const bounds = anchor.getBoundingClientRect();
            const width = Math.min(300, window.innerWidth - 16);
            const left = Math.min(
                Math.max(bounds.right - width, 8),
                window.innerWidth - width - 8,
            );
            setTeamPreviewPosition({ top: Math.round(bounds.bottom + 7), left: Math.round(left) });
        };

        updatePosition();
        window.addEventListener("resize", updatePosition);
        window.addEventListener("scroll", updatePosition, true);
        return () => {
            window.removeEventListener("resize", updatePosition);
            window.removeEventListener("scroll", updatePosition, true);
        };
    }, [teamPreviewMounted, teamPreviewProjectId, projectId]);

    useEffect(() => {
        if (!teamPreviewMounted) return;
        const closeOnEscape = (event: KeyboardEvent) => {
            if (event.key === "Escape") closeTeamPreview();
        };
        document.addEventListener("keydown", closeOnEscape);
        return () => document.removeEventListener("keydown", closeOnEscape);
    }, [teamPreviewMounted]);

    useEffect(() => {
        if (!topIntelligenceOpen) return;
        const closeOnOutsideClick = (event: PointerEvent) => {
            const menu = topNavigationRef.current?.querySelector(".top-nav-menu");
            if (event.target instanceof Node && !menu?.contains(event.target)) {
                setTopIntelligenceOpen(false);
            }
        };
        const closeOnEscape = (event: KeyboardEvent) => {
            if (event.key === "Escape") setTopIntelligenceOpen(false);
        };
        document.addEventListener("pointerdown", closeOnOutsideClick);
        document.addEventListener("keydown", closeOnEscape);
        return () => {
            document.removeEventListener("pointerdown", closeOnOutsideClick);
            document.removeEventListener("keydown", closeOnEscape);
        };
    }, [topIntelligenceOpen]);

    useEffect(() => {
        if (!brandAnimating) return;
        const timer = window.setTimeout(
            () => setBrandAnimating(false),
            brandAnimationDuration,
        );
        return () => window.clearTimeout(timer);
    }, [brandAnimating]);

    useLayoutEffect(() => {
        if (!sidebarCollapsed || flyingInitials.length === 0) return;
        const topNavigation = topNavigationRef.current;
        const flightLayer = navigationFlightRef.current;
        if (!topNavigation || !flightLayer) return;

        topNavigation.classList.add("top-navigation--expanded");
        const targetPositions = new Map(
            flyingInitials.map(({ id }) => {
                const target = topNavigation.querySelector<HTMLElement>(
                    `[data-nav-target="${id}"]`,
                );
                const targetBounds = target?.closest<HTMLElement>(".nav-link")?.getBoundingClientRect();
                return [
                    id,
                    targetBounds
                        ? {
                            left: targetBounds.left + targetBounds.width / 2,
                            top: targetBounds.top + targetBounds.height / 2,
                        }
                        : null,
                ] as const;
            }),
        );
        topNavigation.classList.remove("top-navigation--expanded");

        const animations = flyingInitials.flatMap(({ id, left, top }) => {
            const initial = flightLayer.querySelector<HTMLElement>(
                `[data-nav-flight="${id}"]`,
            );
            const target = targetPositions.get(id);
            if (!target || !initial) return [];

            const offsetX = target.left - left;
            const offsetY = target.top - top;
            return [initial.animate(
                [
                    { transform: "translate(-50%, -50%) scale(1)" },
                    {
                        transform: `translate(${offsetX}px, ${offsetY}px) translate(-50%, -50%) scale(0.9)`,
                    },
                ],
                {
                    duration: navigationFlightDuration,
                    easing: "cubic-bezier(0.16, 1, 0.3, 1)",
                    fill: "forwards",
                },
            )];
        });

        const timer = window.setTimeout(() => {
            setFlyingInitials([]);
            setCompactNavExpanded(true);
        }, navigationFlightDuration);
        return () => {
            window.clearTimeout(timer);
            animations.forEach((animation) => animation.cancel());
        };
    }, [flyingInitials, sidebarCollapsed]);

    function toggleTheme(event: MouseEvent<HTMLButtonElement>) {
        const nextTheme = theme === "dark" ? "light" : "dark";
        const bounds = event.currentTarget.getBoundingClientRect();
        const originX = event.clientX || bounds.left + bounds.width / 2;
        const originY = event.clientY || bounds.top + bounds.height / 2;
        const root = document.documentElement;
        root.style.setProperty("--theme-wipe-x", `${originX}px`);
        root.style.setProperty("--theme-wipe-y", `${originY}px`);

        const updateTheme = () => {
            root.dataset.theme = nextTheme;
            setTheme(nextTheme);
        };
        const transitionDocument = document as Document & {
            startViewTransition?: (update: () => void) => {
                finished: Promise<void>;
            };
        };

        if (
            !window.matchMedia("(prefers-reduced-motion: reduce)").matches
            && transitionDocument.startViewTransition
        ) {
            root.classList.add("theme-view-transition");
            const transition = transitionDocument.startViewTransition(updateTheme);
            void transition.finished.then(
                () => root.classList.remove("theme-view-transition"),
                () => root.classList.remove("theme-view-transition"),
            );
        } else {
            updateTheme();
        }
    }

    function transitionSidebar(nextCollapsed: boolean) {
        if (!nextCollapsed) {
            setFlyingInitials([]);
            setCompactNavExpanded(false);
            setBrandAnimating(
                !window.matchMedia("(prefers-reduced-motion: reduce)").matches,
            );
            setSidebarCollapsed(false);
            return;
        }

        const links = navigationRef.current?.querySelectorAll<HTMLElement>(
            "[data-sidebar-flight]",
        );
        const flights = links
            ? navigation.flatMap(({ id, shortLabel }) => {
                const source = Array.from(links).find((link) => link.dataset.sidebarFlight === id);
                const bounds = source?.getBoundingClientRect();
                return bounds ? [{
                    id,
                    label: shortLabel,
                    left: bounds.left + bounds.width / 2,
                    top: bounds.top + bounds.height / 2,
                }] : [];
            })
            : [];
        const prefersReducedMotion = window.matchMedia(
            "(prefers-reduced-motion: reduce)",
        ).matches;

        setBrandAnimating(!prefersReducedMotion);
        setFlyingInitials(prefersReducedMotion ? [] : flights);
        setCompactNavExpanded(prefersReducedMotion || flights.length === 0);
        setSidebarCollapsed(true);
    }

    return (
        <div
            className="app-layout"
            onPointerMove={moveCursorGlow}
            onPointerLeave={hideCursorGlow}
        >
            <span className="cursor-glow" ref={cursorGlowRef} aria-hidden="true" />
            <aside
                className={`sidebar ${sidebarCollapsed ? "sidebar--collapsed" : ""}`}
                aria-hidden={sidebarCollapsed}
            >
                <div className="sidebar-header">
                    <Link
                        className={`brand ${brandAnimating ? "brand--animating" : ""}`}
                        to="/"
                        aria-label="BriefReady home"
                    >
                        <span className="brand-logo-shell">
                            <span className="brand-logo-animation" aria-hidden="true">
                                <img
                                    className="brand-logo-piece brand-logo-piece--word"
                                    src={`/briefready-logo-${theme}-word-hires.png`}
                                    alt=""
                                />
                                <img
                                    className="brand-logo-piece brand-logo-piece--tagline"
                                    src={`/briefready-logo-${theme}-tagline-hires.png`}
                                    alt=""
                                />
                            </span>
                            <img
                                className="brand-logo-compact"
                                src="/briefready-logo.png"
                                alt=""
                                aria-hidden="true"
                            />
                        </span>
                    </Link>
                    <button
                        className="sidebar-toggle"
                        type="button"
                        aria-label="Close sidebar"
                        title="Close sidebar"
                        onClick={() => transitionSidebar(true)}
                    >
                        <PanelLeftClose size={18} />
                    </button>
                </div>

                <Magnetic className="new-project-magnetic">
                    <Link className="new-project-button" to="/brief">
                        <Plus size={18} />
                        <span>New project</span>
                    </Link>
                </Magnetic>

                <nav className="sidebar-nav" ref={navigationRef}>
                    <NavLink
                        data-sidebar-flight="overview"
                        to="/"
                        end
                        className={({ isActive }) => `nav-link ${isActive ? "active" : ""}`}
                    >
                        <LayoutDashboard size={18} />
                        <span className="sidebar-nav-label">Overview</span>
                    </NavLink>
                    <button
                        data-sidebar-flight="intelligence"
                        type="button"
                        className={`nav-link sidebar-intelligence-trigger ${intelligenceOpen ? "active" : ""}`}
                        aria-expanded={intelligenceOpen}
                        onClick={() => setIntelligenceOpen((open) => !open)}
                    >
                        <Network size={18} />
                        <span className="sidebar-nav-label">Intelligence</span>
                        <ChevronDown className="sidebar-chevron" size={15} />
                    </button>
                    {intelligenceOpen && <div className="sidebar-intelligence-links">
                        {intelligence.map(({ label, path, icon: Icon }) => (
                            <NavLink
                                key={path}
                                to={`${path}${projectId ? `?projectId=${projectId}` : ""}`}
                                className={({ isActive }) => `nav-link sidebar-intelligence-link ${isActive ? "active" : ""}`}
                            >
                                <Icon size={16} />
                                <span>{label}</span>
                            </NavLink>
                        ))}
                    </div>}
                    <NavLink
                        data-sidebar-flight="history"
                        to="/history"
                        className={({ isActive }) => `nav-link ${isActive ? "active" : ""}`}
                    >
                        <History size={18} />
                        <span className="sidebar-nav-label">Brief History</span>
                    </NavLink>
                    <Link className="nav-link sidebar-team-link" to={`/team?projectId=${projectId}`}>
                        <Users size={18} />
                        <span className="sidebar-nav-label">Team &amp; Access</span>
                    </Link>
                </nav>

                <footer className="sidebar-footer">
                    <div className="sidebar-signature">
                        <div className="sidebar-signature-art" aria-hidden="true">
                            <span className="sidebar-signature-glow" />
                            <svg viewBox="0 0 88 88" focusable="false">
                                <circle
                                    className="sidebar-signature-orbit"
                                    cx="44"
                                    cy="44"
                                    r="31"
                                />
                                <g className="sidebar-signature-particles">
                                    <circle cx="44" cy="8" r="2.2" />
                                    <circle cx="76" cy="54" r="1.8" />
                                    <circle cx="13" cy="30" r="1.6" />
                                </g>
                                <path
                                    className="sidebar-signature-star"
                                    d="M44 21 48.5 39.5 67 44 48.5 48.5 44 67 39.5 48.5 21 44 39.5 39.5Z"
                                />
                            </svg>
                        </div>
                        <p className="sidebar-signature-tagline">
                            <span aria-hidden="true">✦ </span>Clarity before commitment.
                        </p>
                        <p className="sidebar-signature-support">
                            Built for better beginnings.
                        </p>
                        <p className="sidebar-signature-credit">BRIEFREADY · 2026</p>
                    </div>

                    <section className="sidebar-disclaimer" aria-labelledby="sidebar-disclaimer-title">
                        <h2 id="sidebar-disclaimer-title">
                            <Info size={14} aria-hidden="true" />
                            <span>A quick note</span>
                        </h2>
                        <p>
                            AI can be incomplete or inaccurate. Verify key details before deciding.
                        </p>
                    </section>
                </footer>

            </aside>

            <div className="main-area">
                <header className="topbar">
                    {sidebarCollapsed && (
                            <button
                                className="sidebar-reopen"
                                type="button"
                                aria-label="Open sidebar"
                                title="Open sidebar"
                                onClick={() => transitionSidebar(false)}
                            >
                                <PanelLeftOpen size={18} />
                            </button>
                    )}
                    {sidebarCollapsed && <>
                        <Link
                            className={`brand topbar-brand ${brandAnimating ? "brand--animating" : ""}`}
                            to="/"
                            aria-label="BriefReady home"
                        >
                            <span className="brand-logo-shell">
                                <span className="brand-logo-animation" aria-hidden="true">
                                    <img className="brand-logo-piece brand-logo-piece--word" src={`/briefready-logo-${theme}-word-hires.png`} alt="" />
                                    <img className="brand-logo-piece brand-logo-piece--tagline" src={`/briefready-logo-${theme}-tagline-hires.png`} alt="" />
                                </span>
                            </span>
                        </Link>
                        <nav
                            ref={topNavigationRef}
                            className={`top-navigation ${compactNavExpanded ? "top-navigation--expanded" : ""} ${flyingInitials.length > 0 ? "top-navigation--flying" : ""}`}
                            aria-label="Primary navigation"
                        >
                        <NavLink
                            to="/"
                            end
                            aria-label="Overview"
                            title="Overview"
                            onClick={() => setTopIntelligenceOpen(false)}
                            className={({ isActive }) => `nav-link ${isActive ? "active" : ""}`}
                        >
                            <span className="top-nav-initial" aria-hidden="true">O</span>
                            <span className="top-nav-label" data-nav-target="overview">Overview</span>
                        </NavLink>
                        <div className={`top-nav-menu ${topIntelligenceOpen ? "top-nav-menu--open" : ""}`}>
                            <button className="nav-link" type="button" aria-label="Intelligence" title="Intelligence" aria-expanded={topIntelligenceOpen} onClick={() => setTopIntelligenceOpen((open) => !open)}>
                                <span className="top-nav-initial" aria-hidden="true">I</span>
                                <span className="top-nav-label" data-nav-target="intelligence">Intelligence</span>
                                <ChevronDown size={14} />
                            </button>
                            <div className="top-nav-dropdown">
                                {intelligence.map(({ label, path }) => (
                                    <NavLink key={path} to={`${path}${projectId ? `?projectId=${projectId}` : ""}`} onClick={() => setTopIntelligenceOpen(false)}>{label}</NavLink>
                                ))}
                            </div>
                        </div>
                        <NavLink
                            to="/history"
                            aria-label="Brief History"
                            title="Brief History"
                            onClick={() => setTopIntelligenceOpen(false)}
                            className={({ isActive }) => `nav-link ${isActive ? "active" : ""}`}
                        >
                            <span className="top-nav-initial" aria-hidden="true">BH</span>
                            <span className="top-nav-label" data-nav-target="history">Brief History</span>
                        </NavLink>
                        </nav>
                    </>}
                    {flyingInitials.length > 0 && (
                        <div className="navigation-flight-layer" ref={navigationFlightRef} aria-hidden="true">
                            {flyingInitials.map((initial) => <span className="navigation-flight-initial" key={initial.id} data-nav-flight={initial.id} style={{ left: initial.left, top: initial.top }}>{initial.label}</span>)}
                        </div>
                    )}
                    <div className="topbar-actions">
                        {sidebarCollapsed && projects.length > 0 && <select className="topbar-project-switcher" aria-label="Switch project" value={projectId} onChange={(event) => setParams({ projectId: event.target.value }, { replace: true })}>
                            {projects.map((project) => <option key={project.id} value={project.id}>{project.name}</option>)}
                        </select>}
                        <div
                            className="team-avatar-preview"
                            ref={teamAvatarRegionRef}
                            onPointerEnter={(event) => {
                                if (event.pointerType === "mouse") openTeamPreview();
                            }}
                            onPointerLeave={(event) => {
                                if (event.pointerType === "mouse") scheduleTeamPreviewClose();
                            }}
                            onFocusCapture={(event) => {
                                if (event.target instanceof HTMLElement
                                        && event.target.matches(":focus-visible")) openTeamPreview();
                            }}
                            onBlurCapture={(event) => {
                                const nextTarget = event.relatedTarget;
                                if (nextTarget instanceof Node
                                        && (teamAvatarRegionRef.current?.contains(nextTarget)
                                            || teamPreviewRef.current?.contains(nextTarget))) return;
                                scheduleTeamPreviewClose();
                            }}
                        >
                            <button
                                className="team-avatar-stack"
                                type="button"
                                title="Team & Access"
                                aria-label="Team & Access"
                                aria-expanded={isTeamPreviewOpen}
                                aria-controls="project-team-preview"
                                onClick={() => {
                                    closeTeamPreview();
                                    navigate(`/team?projectId=${projectId}`);
                                }}
                            >
                                {membersLoading
                                    ? [0, 1, 2].map((item) => <Skeleton className="team-avatar-stack__skeleton" width={26} height={26} key={item} />)
                                    : members.slice(0, 3).map((member) => <AnimalAvatar
                                        className="team-avatar-stack__avatar"
                                        decorative
                                        identity={member.userId}
                                        animalIndex={animalAvatarAssignments.get(member.userId)}
                                        name={member.displayName || member.email}
                                        size="small"
                                        key={member.userId}
                                    />)}
                                {!membersLoading && members.length > 3 && <span className="team-avatar-stack__more">+{members.length - 3}</span>}
                                {!membersLoading && members.length === 0 && <Users size={17} />}
                            </button>
                            <button
                                className="team-preview-toggle"
                                type="button"
                                aria-label={isTeamPreviewOpen ? "Hide project team preview" : "Preview project team"}
                                aria-expanded={isTeamPreviewOpen}
                                aria-controls="project-team-preview"
                                onClick={() => isTeamPreviewOpen ? closeTeamPreview() : openTeamPreview()}
                            >
                                <ChevronDown size={14} aria-hidden="true" />
                            </button>
                        </div>
                        {teamPreviewMounted && teamPreviewProjectId === projectId && teamPreviewPosition && createPortal(
                            <section
                                id="project-team-preview"
                                ref={teamPreviewRef}
                                className={`team-preview-popover ${isTeamPreviewOpen ? "team-preview-popover--open" : "team-preview-popover--closing"}`}
                                style={{ top: teamPreviewPosition.top, left: teamPreviewPosition.left }}
                                aria-labelledby="project-team-preview-title"
                                onPointerEnter={(event) => {
                                    if (event.pointerType === "mouse") openTeamPreview();
                                }}
                                onPointerLeave={(event) => {
                                    if (event.pointerType === "mouse") scheduleTeamPreviewClose();
                                }}
                            >
                                <header className="team-preview-popover__header">
                                    <div>
                                        <h2 id="project-team-preview-title">Project Team</h2>
                                        <p>{projects.find((project) => project.id === projectId)?.name || "Selected project"}</p>
                                    </div>
                                    <span>{members.length}</span>
                                </header>
                                {membersLoading ? (
                                    <p className="team-preview-popover__empty" role="status">Loading team…</p>
                                ) : members.length > 0 ? (
                                    <ul className="team-preview-list">
                                        {members.map((member) => {
                                            const displayName = member.displayName || member.email;
                                            const isOwner = member.role === "OWNER";
                                            const isCurrentUser = member.userId === user?.id;
                                            return (
                                                <li className={`team-preview-member${isOwner ? " team-preview-member--owner" : ""}`} key={member.userId}>
                                                    <AnimalAvatar
                                                        className="team-preview-member__avatar"
                                                        decorative
                                                        identity={member.userId}
                                                        animalIndex={animalAvatarAssignments.get(member.userId)}
                                                        name={displayName}
                                                        size="small"
                                                    />
                                                    <div className="team-preview-member__identity">
                                                        <strong>
                                                            <span className="team-preview-member__name">{displayName}</span>
                                                            {isCurrentUser && <span className="team-preview-member__you">You</span>}
                                                        </strong>
                                                        <small>{projectRoleLabels[member.role]}</small>
                                                    </div>
                                                    {isOwner && <span className="team-preview-member__owner" title="Project owner"><Crown size={13} aria-hidden="true" />Owner</span>}
                                                </li>
                                            );
                                        })}
                                    </ul>
                                ) : (
                                    <p className="team-preview-popover__empty">No project members found.</p>
                                )}
                            </section>,
                            document.body,
                        )}
                        <button
                            className="theme-toggle"
                            type="button"
                            aria-label={`Switch to ${theme === "dark" ? "light" : "dark"} mode`}
                            aria-pressed={theme === "dark"}
                            title={`Switch to ${theme === "dark" ? "light" : "dark"} mode`}
                            onClick={toggleTheme}
                        >
                            <span className="theme-toggle__track" aria-hidden="true">
                                <span className="theme-toggle__thumb">
                                    {theme === "dark"
                                        ? <MoonStars size={15} weight="duotone" />
                                        : <Sun size={15} weight="duotone" />}
                                </span>
                            </span>
                            <span className="theme-toggle__label">
                                {theme === "dark" ? "Dark mode" : "Light mode"}
                            </span>
                        </button>
                        <button className="topbar-logout" type="button" aria-label="Sign out" title="Sign out" onClick={() => void logout().finally(() => navigate("/login", { replace: true }))}>
                            <LogOut size={16} />
                        </button>
                    </div>
                </header>

                <main className="page-content">
                    <Outlet />
                </main>
            </div>
        </div>
    );
}

export default AppLayout;
