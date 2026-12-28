import { useEffect, useRef, useState, type FormEvent, type MouseEvent } from "react";
import axios from "axios";
import { MoonStars, Sun } from "@phosphor-icons/react";
import { Copy } from "lucide-react";
import { Navigate, useLocation, useNavigate } from "react-router-dom";
import { useAuth } from "../contexts/useAuth";
import "./AuthPage.css";

const DEMO_EMAIL = "demo123@gmail.com";
const DEMO_PASSWORD = "demo12345678";

function AuthPage() {
    const { user, login, register } = useAuth();
    const location = useLocation();
    const navigate = useNavigate();
    const [mode, setMode] = useState<"login" | "register">("login");
    const [email, setEmail] = useState("");
    const [password, setPassword] = useState("");
    const [displayName, setDisplayName] = useState("");
    const [error, setError] = useState("");
    const [copyToast, setCopyToast] = useState<{ message: string; tone: "success" | "error" } | null>(null);
    const [submitting, setSubmitting] = useState(false);
    const [theme, setTheme] = useState<"light" | "dark">(() =>
        document.documentElement.dataset.theme === "dark" ? "dark" : "light",
    );
    const [playEntrance] = useState(() => {
        try {
            return window.sessionStorage.getItem("briefready-auth-logo-seen") !== "1";
        } catch {
            return false;
        }
    });
    const authGateRef = useRef<HTMLElement>(null);
    const hexCanvasRef = useRef<HTMLCanvasElement>(null);

    useEffect(() => {
        const gate = authGateRef.current;
        const canvas = hexCanvasRef.current;
        if (!gate || !canvas || window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
        const activeGate = gate as HTMLElement;
        const activeCanvas = canvas as HTMLCanvasElement;
        const maybeContext = activeCanvas.getContext("2d");
        if (!maybeContext) return;
        const context = maybeContext as CanvasRenderingContext2D;

        const hexRadius = 30;
        const hexHeight = Math.sqrt(3) * hexRadius;
        const hoverRadius = 132;
        const hoverFalloff = 46;
        const trail: { x: number; y: number; time: number }[] = [];
        let width = 0;
        let height = 0;
        let pixelRatio = 1;
        let pointerActive = false;
        let pointer: { x: number; y: number } | null = null;
        let sweepStarted = performance.now() + 400;
        let sweepDirectionIndex = -1;
        let lastSweepCycle = -1;
        let frameId = 0;
        let idleTimeout: number | undefined;

        function chooseSweepDirection(previous: number) {
            const direction = Math.floor(Math.random() * 4);
            if (previous < 0 || direction !== previous) return direction;
            return (direction + 1 + Math.floor(Math.random() * 3)) % 4;
        }

        function getSweepCoordinates(x: number, y: number) {
            const normalizedX = x / Math.max(width, 1);
            const normalizedY = y / Math.max(height, 1);
            if (sweepDirectionIndex === 1) {
                return { progress: (1 - normalizedX + normalizedY) / 2, lateral: (normalizedX + normalizedY - 1) / 2 };
            }
            if (sweepDirectionIndex === 2) {
                return { progress: 1 - (normalizedX + normalizedY) / 2, lateral: (normalizedX - normalizedY) / 2 };
            }
            if (sweepDirectionIndex === 3) {
                return { progress: (1 + normalizedX - normalizedY) / 2, lateral: (normalizedX + normalizedY - 1) / 2 };
            }
            return { progress: (normalizedX + normalizedY) / 2, lateral: (normalizedX - normalizedY) / 2 };
        }

        function resizeCanvas() {
            const bounds = activeGate.getBoundingClientRect();
            width = bounds.width;
            height = bounds.height;
            pixelRatio = Math.min(window.devicePixelRatio || 1, 2);
            activeCanvas.width = Math.round(width * pixelRatio);
            activeCanvas.height = Math.round(height * pixelRatio);
            context.setTransform(pixelRatio, 0, 0, pixelRatio, 0, 0);
        }

        function startSweep() {
            pointerActive = false;
            pointer = null;
            sweepStarted = performance.now();
            lastSweepCycle = -1;
        }

        function scheduleSweep() {
            window.clearTimeout(idleTimeout);
            idleTimeout = window.setTimeout(startSweep, 400);
        }

        function movePointer(event: PointerEvent) {
            if (event.pointerType !== "mouse") return;
            const bounds = activeGate.getBoundingClientRect();
            const point = { x: event.clientX - bounds.left, y: event.clientY - bounds.top };
            const now = performance.now();
            const previous = trail[trail.length - 1];
            if (!previous || now - previous.time > 900) {
                trail.push({ ...point, time: now });
            } else {
                const distance = Math.hypot(point.x - previous.x, point.y - previous.y);
                if (distance > 2) {
                    const steps = Math.ceil(distance / 8);
                    for (let step = 1; step <= steps; step += 1) {
                        const progress = step / steps;
                        trail.push({
                            x: previous.x + (point.x - previous.x) * progress,
                            y: previous.y + (point.y - previous.y) * progress,
                            time: now,
                        });
                    }
                }
            }
            if (trail.length > 72) trail.splice(0, trail.length - 72);
            pointer = point;
            pointerActive = true;
            sweepStarted = Number.POSITIVE_INFINITY;
            scheduleSweep();
        }

        function render(now: number) {
            context.clearRect(0, 0, width, height);
            const isDark = document.documentElement.dataset.theme === "dark";
            const strokeColor = isDark ? "255, 164, 92" : "245, 104, 35";
            const sweepElapsed = now - sweepStarted;
            const sweepDuration = 4200;
            const sweepCycle = sweepDuration;
            if (sweepElapsed >= 0) {
                const cycleIndex = Math.floor(sweepElapsed / sweepCycle);
                if (cycleIndex !== lastSweepCycle) {
                    sweepDirectionIndex = chooseSweepDirection(sweepDirectionIndex);
                    lastSweepCycle = cycleIndex;
                }
            }
            const sweepPhase = sweepElapsed >= 0 ? (sweepElapsed % sweepCycle) / sweepCycle : -1;
            const sweepProgress = sweepPhase >= 0 && sweepPhase < sweepDuration / sweepCycle
                ? -0.22 + (sweepPhase / (sweepDuration / sweepCycle)) * 1.44
                : -1;

            for (let column = -2; column < width / (hexRadius * 1.5) + 2; column += 1) {
                const centerX = column * hexRadius * 1.5;
                const rowOffset = (Math.abs(column) % 2) * hexHeight / 2;
                for (let row = -2; row < height / hexHeight + 2; row += 1) {
                    const centerY = row * hexHeight + rowOffset;
                    let strength = 0;

                    if (pointerActive && pointer) {
                        for (const sample of trail) {
                            const age = now - sample.time;
                            if (age > 900) continue;
                            const dx = centerX - sample.x;
                            const dy = centerY - sample.y;
                            const distanceSquared = dx * dx + dy * dy;
                            if (distanceSquared > hoverRadius * hoverRadius) continue;
                            const intensity = Math.exp(-distanceSquared / (2 * hoverFalloff * hoverFalloff)) * Math.exp(-age / 680);
                            strength = Math.max(strength, intensity);
                        }
                    } else if (sweepProgress >= 0) {
                        const coordinates = getSweepCoordinates(centerX, centerY);
                        const growth = Math.min(1, Math.max(0, (sweepProgress + 0.22) / 1.44));
                        const easedGrowth = growth * growth * (3 - 2 * growth);
                        const curveDirection = sweepDirectionIndex === 1 || sweepDirectionIndex === 2 ? -1 : 1;
                        const curveOffset = curveDirection * 0.11 * Math.sin(Math.PI * easedGrowth);
                        const curvedLateral = coordinates.lateral - curveOffset;
                        const lateralLimit = 0.012 + easedGrowth * 0.5;
                        const distanceBehindFront = sweepProgress - coordinates.progress;
                        if (Math.abs(curvedLateral) <= lateralLimit && distanceBehindFront >= -0.025) {
                            const edgeFade = 1 - Math.abs(curvedLateral) / lateralLimit;
                            strength = 0.72 * (0.32 + easedGrowth * 0.68) * edgeFade
                                * Math.exp(-Math.max(0, distanceBehindFront) / 0.19);
                        }
                    }

                    if (strength < 0.018) continue;
                    context.beginPath();
                    for (let vertex = 0; vertex < 6; vertex += 1) {
                        const angle = (Math.PI / 3) * vertex;
                        const x = centerX + hexRadius * Math.cos(angle);
                        const y = centerY + hexRadius * Math.sin(angle);
                        if (vertex === 0) context.moveTo(x, y);
                        else context.lineTo(x, y);
                    }
                    context.closePath();
                    context.strokeStyle = `rgba(${strokeColor}, ${Math.min(0.72, strength * 0.82)})`;
                    context.lineWidth = 1.15;
                    context.stroke();
                }
            }
            frameId = window.requestAnimationFrame(render);
        }

        resizeCanvas();
        const resizeObserver = new ResizeObserver(resizeCanvas);
        resizeObserver.observe(activeGate);
        activeGate.addEventListener("pointermove", movePointer);
        activeGate.addEventListener("pointerleave", scheduleSweep);
        frameId = window.requestAnimationFrame(render);

        return () => {
            window.cancelAnimationFrame(frameId);
            window.clearTimeout(idleTimeout);
            resizeObserver.disconnect();
            activeGate.removeEventListener("pointermove", movePointer);
            activeGate.removeEventListener("pointerleave", scheduleSweep);
        };
    }, []);

    useEffect(() => {
        if (playEntrance) {
            try {
                window.sessionStorage.setItem("briefready-auth-logo-seen", "1");
            } catch {
                // The entrance animation remains limited to this component mount if storage is unavailable.
            }
        }
    }, [playEntrance]);

    useEffect(() => {
        document.documentElement.dataset.theme = theme;
        try {
            window.localStorage.setItem("briefready-theme", theme);
        } catch (storageError) {
            console.warn("Could not save the color theme preference.", storageError);
        }
    }, [theme]);

    if (user) return <Navigate to="/" replace />;

    const logoTheme = document.documentElement.dataset.theme === "dark" ? "dark" : "light";

    function toggleTheme(event: MouseEvent<HTMLButtonElement>) {
        const nextTheme = theme === "dark" ? "light" : "dark";
        const bounds = event.currentTarget.getBoundingClientRect();
        const root = document.documentElement;
        root.style.setProperty("--theme-wipe-x", `${event.clientX || bounds.left + bounds.width / 2}px`);
        root.style.setProperty("--theme-wipe-y", `${event.clientY || bounds.top + bounds.height / 2}px`);
        const updateTheme = () => {
            root.dataset.theme = nextTheme;
            setTheme(nextTheme);
        };
        const transitionDocument = document as Document & {
            startViewTransition?: (update: () => void) => { finished: Promise<void> };
        };

        if (!window.matchMedia("(prefers-reduced-motion: reduce)").matches && transitionDocument.startViewTransition) {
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

    async function submit(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        setError("");
        setSubmitting(true);
        try {
            if (mode === "register") {
                await register(email, password, displayName);
            } else {
                await login(email, password);
            }
            const from = (location.state as { from?: { pathname?: string; search?: string; hash?: string } } | null)
                ?.from;
            navigate(from ? `${from.pathname ?? "/"}${from.search ?? ""}${from.hash ?? ""}` : "/", { replace: true });
        } catch (caught) {
            setError(axios.isAxiosError<{ message?: string }>(caught)
                ? caught.response?.data?.message ?? "Authentication failed. Try again."
                : "Authentication failed. Try again.");
        } finally {
            setSubmitting(false);
        }
    }

    async function copyCredential(value: string, label: string) {
        try {
            await navigator.clipboard.writeText(value);
            setCopyToast({ message: `${label} copied to clipboard.`, tone: "success" });
        } catch {
            setCopyToast({ message: "Could not copy the credential. Please select and copy it manually.", tone: "error" });
        }
    }

    return (
        <main ref={authGateRef} className={`auth-gate${playEntrance ? " auth-gate--entrance" : ""}`}>
            <div className="auth-gate__hex-field" aria-hidden="true"><canvas ref={hexCanvasRef} /></div>
            <button
                className="theme-toggle auth-gate__theme-toggle"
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
                <span className="theme-toggle__label">{theme === "dark" ? "Dark mode" : "Light mode"}</span>
            </button>
            <section className="auth-gate__brand-panel" aria-label="BriefReady">
                <div className="auth-gate__brand-content">
                    <span className="auth-gate__logo-frame" role="img" aria-label="BriefReady">
                        <span className="auth-gate__logo-animation" aria-hidden="true">
                            <img
                                className="auth-gate__logo-piece auth-gate__logo-piece--word"
                                src={`/briefready-logo-${logoTheme}-word-hires.png`}
                                alt=""
                            />
                            <img
                                className="auth-gate__logo-piece auth-gate__logo-piece--tagline"
                                src={`/briefready-logo-${logoTheme}-tagline-hires.png`}
                                alt=""
                            />
                        </span>
                    </span>
                    <p>Clarity before commitment.</p>
                    <span>Turn early conversations into decisions your team can stand behind.</span>
                </div>
            </section>
            <section className="auth-gate__form-panel" aria-labelledby="auth-title">
                <div className="auth-gate__panel">
                    <p className="auth-gate__eyebrow">YOUR PROJECT WORKSPACE</p>
                    <h1 id="auth-title">{mode === "login" ? "Welcome back" : "Create your account"}</h1>
                    <p className="auth-gate__intro">{mode === "login" ? "Sign in to continue to your project workspace." : "Set up your account to start building clearer project briefs."}</p>
                    <form className="auth-gate__form" onSubmit={submit}>
                        {mode === "register" && <label>Name<input autoComplete="name" value={displayName} onChange={(event) => setDisplayName(event.target.value)} maxLength={100} required /></label>}
                        <label>Email<input type="email" autoComplete="email" value={email} onChange={(event) => setEmail(event.target.value)} maxLength={320} required /></label>
                        <label>Password<input type="password" autoComplete={mode === "login" ? "current-password" : "new-password"} value={password} onChange={(event) => setPassword(event.target.value)} minLength={12} maxLength={72} required /></label>
                        {error && <p className="auth-gate__error" role="alert">{error}</p>}
                        <button type="submit" disabled={submitting}>{submitting ? "Please wait…" : mode === "login" ? "Sign in" : "Create account"}</button>
                    </form>
                    <p className="auth-gate__switch">{mode === "login" ? "New to BriefReady?" : "Already have an account?"}{" "}<button type="button" onClick={() => { setError(""); setMode(mode === "login" ? "register" : "login"); }}>{mode === "login" ? "Create an account" : "Sign in"}</button></p>
                    {mode === "login" && <section className="auth-gate__demo" aria-labelledby="demo-account-title">
                        <div className="auth-gate__demo-heading">
                            <span>HACKATHON DEMO</span>
                            <h2 id="demo-account-title">Hackathon Demo Credentials</h2>
                        </div>
                        <div className="auth-gate__demo-row">
                            <span>Email</span>
                            <code>{DEMO_EMAIL}</code>
                            <button type="button" aria-label="Copy email" title="Copy email"
                                onClick={() => void copyCredential(DEMO_EMAIL, "Email")}><Copy size={15} /></button>
                        </div>
                        <div className="auth-gate__demo-row">
                            <span>Password</span>
                            <code>{DEMO_PASSWORD}</code>
                            <button type="button" aria-label="Copy password" title="Copy password"
                                onClick={() => void copyCredential(DEMO_PASSWORD, "Password")}><Copy size={15} /></button>
                        </div>
                        {copyToast && <p className={`auth-gate__demo-toast auth-gate__demo-toast--${copyToast.tone}`}
                            role={copyToast.tone === "error" ? "alert" : "status"} aria-live="polite">{copyToast.message}</p>}
                    </section>}
                </div>
            </section>
        </main>
    );
}

export default AuthPage;
