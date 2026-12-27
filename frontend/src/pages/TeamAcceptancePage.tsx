import { useEffect, useRef, useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import { acceptTeamToken, getApiErrorMessage } from "../services/projectApi";

function TeamAcceptancePage({ kind }: { kind: "invite" | "ownership" }) {
    const [params] = useSearchParams();
    const navigate = useNavigate();
    const [message, setMessage] = useState("Accepting your invitation…");
    const [error, setError] = useState("");
    const acceptedRequest = useRef(false);

    useEffect(() => {
        const token = params.get("token");
        if (acceptedRequest.current) return;
        if (!token) {
            setError("This link does not contain an invitation token.");
            return;
        }
        acceptedRequest.current = true;
        acceptTeamToken(kind, token)
            .then((result) => {
                setMessage(result.message);
                if (result.accepted && result.projectId) {
                    window.setTimeout(() => navigate(`/team?projectId=${result.projectId}`, { replace: true }), 900);
                }
            })
            .catch((reason: unknown) => setError(getApiErrorMessage(reason, "This invitation could not be accepted.")));
    }, [kind, navigate, params]);

    return <main className="acceptance-page"><h1>{kind === "invite" ? "Project invitation" : "Ownership transfer"}</h1>{error ? <p role="alert">{error}</p> : <p role="status">{message}</p>}<Link to="/">Return to BriefReady</Link></main>;
}

export default TeamAcceptancePage;
