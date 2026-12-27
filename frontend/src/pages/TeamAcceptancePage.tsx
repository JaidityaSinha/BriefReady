import { useEffect, useRef, useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import Skeleton from "../components/ui/Skeleton";
import { acceptTeamToken, getApiErrorMessage } from "../services/projectApi";

function TeamAcceptancePage({ kind }: { kind: "invite" | "ownership" }) {
    const [params] = useSearchParams();
    const navigate = useNavigate();
    const token = params.get("token");
    const [message, setMessage] = useState("Accepting your invitation…");
    const [error, setError] = useState("");
    const [processedToken, setProcessedToken] = useState("");
    const acceptedRequest = useRef<string | null>(null);

    useEffect(() => {
        if (!token) return;
        if (acceptedRequest.current === token) return;
        acceptedRequest.current = token;
        acceptTeamToken(kind, token)
            .then((result) => {
                setMessage(result.message);
                if (result.accepted && result.projectId) {
                    window.setTimeout(() => navigate(`/team?projectId=${result.projectId}`, { replace: true }), 900);
                }
            })
            .catch((reason: unknown) => setError(getApiErrorMessage(reason, "This invitation could not be accepted.")))
            .finally(() => setProcessedToken(token));
    }, [kind, navigate, token]);

    return <main className="acceptance-page">
        <h1>{kind === "invite" ? "Project invitation" : "Ownership transfer"}</h1>
        {error ? <p role="alert">{error}</p>
            : !token ? <p role="alert">This link does not contain an invitation token.</p>
                : processedToken !== token ? <div className="acceptance-loading-skeleton" role="status" aria-label={message}>
                    <Skeleton width="86%" height={11} />
                    <Skeleton width="66%" height={11} />
                    <Skeleton width="100%" height={42} />
                </div>
                    : <p role="status">{message}</p>}
        <Link to="/">Return to BriefReady</Link>
    </main>;
}

export default TeamAcceptancePage;
