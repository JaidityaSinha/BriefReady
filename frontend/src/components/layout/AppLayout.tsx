import {
    useEffect,
    useLayoutEffect,
    useRef,
    useState,
    type MouseEvent,
    type PointerEvent as ReactPointerEvent,
} from "react";
import {
    LayoutDashboard,
    Network,
    FileText,
    History,
    Search,
    Plus,
    Info,
    PanelLeftClose,
    PanelLeftOpen,
    LogOut,
} from "lucide-react";
import { MoonStars, Sun } from "@phosphor-icons/react";
import { Link, NavLink, Outlet, useNavigate } from "react-router-dom";
import { useAuth } from "../../contexts/useAuth";
import Magnetic from "../ui/Magnetic";
import "./AppLayout.css";

const navigation = [
    { label: "Overview", shortLabel: "O", path: "/", icon: LayoutDashboard },
    { label: "Project Brief", shortLabel: "PB", path: "/brief", icon: FileText },
    { label: "Provenance Graph", shortLabel: "PG", path: "/graph", icon: Network },
    { label: "Scope Drift", shortLabel: "SD", path: "/scope-drift", icon: Search },
    { label: "Brief History", shortLabel: "BH", path: "/history", icon: History },
];

interface NavigationFlight {
    id: string;
    label: string;
    left: number;
    top: number;
}

const navigationFlightDuration = 1250;
const brandAnimationDuration = 1800;

function AppLayout() {
    const { logout } = useAuth();
    const navigate = useNavigate();
    const navigationRef = useRef<HTMLElement>(null);
    const topNavigationRef = useRef<HTMLElement>(null);
    const navigationFlightRef = useRef<HTMLDivElement>(null);
    const cursorGlowRef = useRef<HTMLSpanElement>(null);
    const [theme, setTheme] = useState<"light" | "dark">(() =>
        document.documentElement.dataset.theme === "dark" ? "dark" : "light",
    );
    const [sidebarCollapsed, setSidebarCollapsed] = useState(false);
    const [compactNavExpanded, setCompactNavExpanded] = useState(sidebarCollapsed);
    const [flyingInitials, setFlyingInitials] = useState<NavigationFlight[]>([]);
    const [brandAnimating, setBrandAnimating] = useState(
        () => !window.matchMedia("(prefers-reduced-motion: reduce)").matches,
    );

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
                const targetBounds = target?.getBoundingClientRect();
                return [
                    id,
                    targetBounds
                        ? {
                            left: targetBounds.left + 22,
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

        const links = navigationRef.current?.querySelectorAll<HTMLAnchorElement>(
            ".nav-link",
        );
        const flights = links
            ? navigation.flatMap(({ shortLabel }, index) => {
                const bounds = links[index]?.getBoundingClientRect();
                return bounds ? [{
                    id: shortLabel.toLowerCase(),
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
                                    className="brand-logo-piece brand-logo-piece--star"
                                    src={`/briefready-logo-${theme}-star.png`}
                                    alt=""
                                />
                                <img
                                    className="brand-logo-piece brand-logo-piece--word"
                                    src={`/briefready-logo-${theme}-word.png`}
                                    alt=""
                                />
                                <img
                                    className="brand-logo-piece brand-logo-piece--tagline"
                                    src={`/briefready-logo-${theme}-tagline.png`}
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
                    {navigation.map(({ label, path, icon: Icon }) => (
                        <NavLink
                            key={path}
                            to={path}
                            end={path === "/"}
                            className={({ isActive }) =>
                                `nav-link ${isActive ? "active" : ""}`
                            }
                        >
                            <Icon size={18} />
                            <span className="sidebar-nav-label">{label}</span>
                        </NavLink>
                    ))}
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
                        <>
                            <button
                                className="sidebar-reopen"
                                type="button"
                                aria-label="Open sidebar"
                                title="Open sidebar"
                                onClick={() => transitionSidebar(false)}
                            >
                                <PanelLeftOpen size={18} />
                            </button>
                            <Link
                                className={`brand topbar-brand ${brandAnimating ? "brand--animating" : ""}`}
                                to="/"
                                aria-label="BriefReady home"
                            >
                                <span className="brand-logo-shell">
                                    <span className="brand-logo-animation" aria-hidden="true">
                                        <img
                                            className="brand-logo-piece brand-logo-piece--star"
                                            src={`/briefready-logo-${theme}-star.png`}
                                            alt=""
                                        />
                                        <img
                                            className="brand-logo-piece brand-logo-piece--word"
                                            src={`/briefready-logo-${theme}-word.png`}
                                            alt=""
                                        />
                                        <img
                                            className="brand-logo-piece brand-logo-piece--tagline"
                                            src={`/briefready-logo-${theme}-tagline.png`}
                                            alt=""
                                        />
                                    </span>
                                </span>
                                <span className="topbar-brand-credit">BRIEFREADY · 2026</span>
                            </Link>
                            <nav
                                ref={topNavigationRef}
                                className={`top-navigation ${compactNavExpanded ? "top-navigation--expanded" : ""} ${flyingInitials.length > 0 ? "top-navigation--flying" : ""}`}
                                aria-label="Primary navigation"
                            >
                                {navigation.map(({ label, shortLabel, path }) => (
                                    <NavLink
                                        key={path}
                                        to={path}
                                        end={path === "/"}
                                        aria-label={label}
                                        title={label}
                                        className={({ isActive }) =>
                                            `nav-link ${isActive ? "active" : ""}`
                                        }
                                    >
                                        <span
                                            className="top-nav-initial"
                                            aria-hidden="true"
                                        >
                                            {shortLabel}
                                        </span>
                                        <span
                                            className="top-nav-label"
                                            data-nav-target={shortLabel.toLowerCase()}
                                        >
                                            {label}
                                        </span>
                                    </NavLink>
                                ))}
                            </nav>
                            {flyingInitials.length > 0 && (
                                <div
                                    className="navigation-flight-layer"
                                    ref={navigationFlightRef}
                                    aria-hidden="true"
                                >
                                    {flyingInitials.map((initial) => (
                                        <span
                                            className="navigation-flight-initial"
                                            key={initial.id}
                                            data-nav-flight={initial.id}
                                            style={{
                                                left: initial.left,
                                                top: initial.top,
                                            }}
                                        >
                                            {initial.label}
                                        </span>
                                    ))}
                                </div>
                            )}
                        </>
                    )}

                    <div className="topbar-actions">
                        <button
                            className="auth-logout"
                            type="button"
                            onClick={() => {
                                void logout()
                                    .catch(() => undefined)
                                    .finally(() => navigate("/login", { replace: true }));
                            }}
                        >
                            <LogOut size={15} aria-hidden="true" />
                            <span>Sign out</span>
                        </button>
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
