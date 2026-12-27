import { useEffect, useState, type FormEvent } from "react";
import axios from "axios";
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

    if (user) return <Navigate to="/" replace />;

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
            <section className="auth-gate__brand-panel" aria-label="BriefReady">
                <div className="auth-gate__hex-field" aria-hidden="true"><span className="auth-gate__hex-sweep" /></div>
                <div className="auth-gate__brand-content">
                    <img
                        className={`auth-gate__logo${pixelReveal ? " auth-gate__logo--pixel-reveal" : ""}`}
                        src={document.documentElement.dataset.theme === "dark" ? "/briefready-logo-dark.png" : "/briefready-logo-light.png"}
                        alt="BriefReady"
                    />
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
