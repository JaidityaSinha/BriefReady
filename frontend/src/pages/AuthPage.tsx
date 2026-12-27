import { useEffect, useState, type FormEvent, type MouseEvent } from "react";
import axios from "axios";
import { MoonStars, Sun } from "@phosphor-icons/react";
import { Navigate, useLocation, useNavigate } from "react-router-dom";
import { useAuth } from "../contexts/useAuth";
import "./AuthPage.css";

function AuthPage() {
    const { user, login, register } = useAuth();
    const location = useLocation();
    const navigate = useNavigate();
    const [mode, setMode] = useState<"login" | "register">("login");
    const [email, setEmail] = useState("");
    const [password, setPassword] = useState("");
    const [displayName, setDisplayName] = useState("");
    const [error, setError] = useState("");
    const [submitting, setSubmitting] = useState(false);
    const [theme, setTheme] = useState<"light" | "dark">(() =>
        document.documentElement.dataset.theme === "dark" ? "dark" : "light",
    );
    const [pixelReveal, setPixelReveal] = useState(() => {
        try {
            return window.sessionStorage.getItem("briefready-auth-logo-seen") !== "1";
        } catch {
            return false;
        }
    });

    useEffect(() => {
        if (pixelReveal) {
            try {
                window.sessionStorage.setItem("briefready-auth-logo-seen", "1");
            } catch {
                // The reveal remains limited to this component mount if storage is unavailable.
            }
            const timeout = window.setTimeout(() => setPixelReveal(false), 1250);
            return () => window.clearTimeout(timeout);
        }
    }, [pixelReveal]);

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

    return (
        <main className="auth-gate">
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
                <div className="auth-gate__hex-field" aria-hidden="true"><span className="auth-gate__hex-sweep" /></div>
                <div className="auth-gate__brand-content">
                    <span className={`auth-gate__logo-frame${pixelReveal ? " auth-gate__logo-frame--resolving" : ""}`}>
                        <img className="auth-gate__logo" src={`/auth-logo-${logoTheme}.png`} alt="BriefReady" />
                        {pixelReveal && <img className="auth-gate__logo-pixel" src={`/auth-logo-${logoTheme}-pixel.png`} alt="" aria-hidden="true" />}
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
                </div>
            </section>
        </main>
    );
}

export default AuthPage;
