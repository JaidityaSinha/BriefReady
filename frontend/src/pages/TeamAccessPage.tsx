import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { Check, CircleAlert, Copy, UserMinus, UserPlus, Crown, LogOut, X } from "lucide-react";
import { useSearchParams } from "react-router-dom";
import { useAuth } from "../contexts/useAuth";
import AnimalAvatar from "../components/ui/AnimalAvatar";
import { getAnimalAvatarAssignments } from "../components/ui/animalAvatarAssignments";
import Skeleton from "../components/ui/Skeleton";
import { acceptReceivedTeamInvitation, getApiErrorMessage, getProjects, getReceivedTeamInvitations, getTeamAudit, getTeamInvitations, getTeamMembers, inviteOwnershipTransfer, inviteTeamMember, leaveProject, rejectReceivedTeamInvitation, removeTeamMember, resendTeamInvitation, revokeTeamInvitation, updateTeamRole } from "../services/projectApi";
import type { ProjectRole, ProjectSummary, ReceivedTeamInvitation, TeamAuditEntry, TeamInvitation, TeamMember } from "../types/api";
import { formatIstDate, formatIstDateTime } from "../utils/dateTime";
import { formatHumanLabel } from "../utils/humanLabels";
import { useRefetchOnFocus } from "../hooks/useRefetchOnFocus";
import { closeReviewAudio, playApprovalChime, playRejectionCue, prepareReviewAudio } from "../utils/reviewFeedback";

type TeamNotice = { message: string; tone: "success" | "error" | "neutral" };

const roleLabel: Record<ProjectRole, string> = {
    OWNER: "Owner",
    PROJECT_MANAGER: "Project Manager",
    DEVELOPER: "Developer",
    VIEWER: "Viewer",
};

function TeamAccessPage() {
    const refreshVersion = useRefetchOnFocus();
    const { user } = useAuth();
    const [params, setParams] = useSearchParams();
    const projectId = params.get("projectId") ?? "";
    const [projects, setProjects] = useState<ProjectSummary[]>([]);
    const [projectsLoaded, setProjectsLoaded] = useState(false);
    const [members, setMembers] = useState<TeamMember[]>([]);
    const [invites, setInvites] = useState<TeamInvitation[]>([]);
    const [receivedInvites, setReceivedInvites] = useState<ReceivedTeamInvitation[]>([]);
    const [receivedInvitesLoading, setReceivedInvitesLoading] = useState(true);
    const [audit, setAudit] = useState<TeamAuditEntry[]>([]);
    const [loadedTeamProjectId, setLoadedTeamProjectId] = useState<string | null>(null);
    const [email, setEmail] = useState("");
    const [role, setRole] = useState<ProjectRole>("DEVELOPER");
    const [error, setError] = useState("");
    const [notice, setNotice] = useState<TeamNotice | null>(null);
    const [sendingInvitation, setSendingInvitation] = useState(false);
    const [resendingInvitationId, setResendingInvitationId] = useState<string | null>(null);
    const [actingOnInvite, setActingOnInvite] = useState<string | null>(null);
    const ownerEventIds = useRef(new Set<string>());
    const teamActionBusy = useRef(false);
    const recipientActionBusy = useRef(false);
    const noticeTimeout = useRef<number | null>(null);
    const projectsLoading = !projectsLoaded;
    const teamLoading = Boolean(projectId && loadedTeamProjectId !== projectId);

    useEffect(() => {
        let active = true;
        getReceivedTeamInvitations()
            .then((items) => {
                if (active) setReceivedInvites(items);
            })
            .catch((reason: unknown) => {
                if (active) setError(getApiErrorMessage(reason));
            })
            .finally(() => {
                if (active) setReceivedInvitesLoading(false);
            });
        return () => {
            active = false;
        };
    }, [refreshVersion]);

    const reload = async (id: string) => {
        const currentMembers = await getTeamMembers(id);
        const currentUser = currentMembers.find((item) => item.userId === user?.id);
        const managerRole = currentUser?.role === "OWNER" || currentUser?.role === "PROJECT_MANAGER";
        const [currentInvites, currentAudit] = managerRole
            ? await Promise.all([getTeamInvitations(id), getTeamAudit(id)])
            : [[], []];
        setMembers(currentMembers);
        setInvites(currentInvites);
        setAudit(currentAudit);
    };

    useEffect(() => {
        let active = true;
        getProjects()
            .then((items) => {
                if (!active) return;
                setProjects(items);
                if (items[0]) {
                    setParams((current) => {
                        if (current.get("projectId")) return current;
                        const next = new URLSearchParams(current);
                        next.set("projectId", items[0].id);
                        return next;
                    }, { replace: true });
                }
            })
            .catch((reason: unknown) => {
                if (active) setError(getApiErrorMessage(reason));
            })
            .finally(() => {
                if (active) setProjectsLoaded(true);
            });
        return () => {
            active = false;
        };
    }, [refreshVersion, setParams]);

    useEffect(() => {
        if (!projectId) {
            setMembers([]);
            setInvites([]);
            setAudit([]);
            setLoadedTeamProjectId(null);
            return;
        }
        let active = true;
        const load = async () => {
            try {
                const currentMembers = await getTeamMembers(projectId);
                const currentUser = currentMembers.find((item) => item.userId === user?.id);
                const managerRole = currentUser?.role === "OWNER" || currentUser?.role === "PROJECT_MANAGER";
                const [currentInvites, currentAudit] = managerRole
                    ? await Promise.all([getTeamInvitations(projectId), getTeamAudit(projectId)])
                    : [[], []];
                if (!active) return;
                setMembers(currentMembers);
                setInvites(currentInvites);
                setAudit(currentAudit);
            } catch (reason: unknown) {
                if (active) setError(getApiErrorMessage(reason));
            } finally {
                if (active) setLoadedTeamProjectId(projectId);
            }
        };
        void load();
        return () => {
            active = false;
        };
    }, [projectId, refreshVersion, user?.id]);

    const me = members.find((member) => member.userId === user?.id);
    const animalAvatarAssignments = getAnimalAvatarAssignments(members.map((member) => member.userId));
    const owner = me?.role === "OWNER";
    const manager = me?.role === "PROJECT_MANAGER";
    const canManage = owner || manager;
    const presentNotice = useCallback((message: string, tone: TeamNotice["tone"]) => {
        setNotice({ message, tone });
        if (noticeTimeout.current != null) window.clearTimeout(noticeTimeout.current);
        noticeTimeout.current = window.setTimeout(() => setNotice(null), tone === "error" ? 6000 : 4200);
    }, []);
    useEffect(() => () => {
        if (noticeTimeout.current != null) window.clearTimeout(noticeTimeout.current);
    }, []);
    const choices = owner
        ? ["PROJECT_MANAGER", "DEVELOPER", "VIEWER"] as ProjectRole[]
        : ["DEVELOPER", "VIEWER"] as ProjectRole[];
    const roleSelection = choices.includes(role) ? role : choices[0];

    const doAction = async (action: () => Promise<unknown>, message?: string) => {
        if (teamActionBusy.current) return null;
        teamActionBusy.current = true;
        const actionAudio = prepareReviewAudio();
        try {
            setError("");
            setNotice(null);
            let result: unknown;
            try {
                result = await action();
            } catch (reason: unknown) {
                presentNotice(getApiErrorMessage(reason), "error");
                if (actionAudio) playRejectionCue(actionAudio);
                return null;
            }
            if (message) {
                presentNotice(message, "success");
                if (actionAudio) playApprovalChime(actionAudio);
            } else {
                closeReviewAudio(actionAudio);
            }
            if (projectId) {
                try {
                    await reload(projectId);
                } catch {
                    presentNotice(message
                        ? `${message} The latest team state could not be refreshed; reload the page to update it.`
                        : "The action succeeded, but team state could not be refreshed; reload the page to update it.", "neutral");
                }
            }
            return result;
        } finally {
            teamActionBusy.current = false;
        }
    };

    const respondToInvitation = async (invitation: ReceivedTeamInvitation, action: "accept" | "reject") => {
        if (recipientActionBusy.current) return;
        recipientActionBusy.current = true;
        const actionAudio = prepareReviewAudio();
        setActingOnInvite(invitation.id);
        setError("");
        setNotice(null);
        try {
            let result: Awaited<ReturnType<typeof acceptReceivedTeamInvitation>>;
            try {
                result = action === "accept"
                    ? await acceptReceivedTeamInvitation(invitation.id)
                    : await rejectReceivedTeamInvitation(invitation.id);
            } catch (reason: unknown) {
                presentNotice(getApiErrorMessage(reason), "error");
                if (actionAudio) playRejectionCue(actionAudio);
                getReceivedTeamInvitations().then(setReceivedInvites).catch(() => undefined);
                return;
            }

            const tone = result.successful
                ? action === "accept" ? "success" : "neutral"
                : "error";
            presentNotice(result.message, tone);
            if (actionAudio) {
                if (!result.successful || action === "reject") playRejectionCue(actionAudio);
                else playApprovalChime(actionAudio);
            }
            try {
                const [availableInvitations, availableProjects] = await Promise.all([
                    getReceivedTeamInvitations(),
                    action === "accept" && result.successful ? getProjects() : Promise.resolve(null),
                ]);
                setReceivedInvites(availableInvitations);
                if (availableProjects) {
                    setProjects(availableProjects);
                    setProjectsLoaded(true);
                    setParams({ projectId: result.projectId });
                }
            } catch {
                presentNotice(`${result.message} The invitation list could not be refreshed; reload the page to update it.`, "neutral");
            }
        } finally {
            recipientActionBusy.current = false;
            setActingOnInvite(null);
        }
    };

    const resendInvitation = async (invitationId: string) => {
        setResendingInvitationId(invitationId);
        await doAction(() => resendTeamInvitation(projectId, invitationId), "Invitation email resent.");
        setResendingInvitationId(null);
    };

    const copy = async (text: string) => {
        await navigator.clipboard.writeText(text);
        presentNotice("Link copied.", "neutral");
    };

    useEffect(() => {
        ownerEventIds.current.clear();
        if (!owner || !projectId || !user?.id) return;

        let active = true;
        let initialized = false;
        const notifyOwner = (entries: TeamAuditEntry[]) => {
            const unseen = entries.filter((entry) => {
                const key = `briefready:team-notice:${user.id}:${projectId}:${entry.id}`;
                try {
                    if (window.localStorage.getItem(key)) return false;
                    window.localStorage.setItem(key, "shown");
                } catch {
                    // Sound and notification feedback are best-effort if storage is unavailable.
                }
                return true;
            });
            if (unseen.length === 0) return;
            const acceptedCount = unseen.filter((entry) => entry.eventType === "INVITATION_ACCEPTED").length;
            const rejectedCount = unseen.length - acceptedCount;
            const tone = rejectedCount > 0 ? "neutral" : "success";
            const message = unseen.length === 1
                ? `${unseen[0].subject || "A collaborator"} ${acceptedCount ? "accepted" : "rejected"} the project invitation.`
                : `Invitation responses: ${acceptedCount} accepted and ${rejectedCount} rejected (${unseen.map((entry) => entry.subject || "recipient").join(", ")}).`;
            presentNotice(message, tone);
            const audio = prepareReviewAudio();
            if (audio) {
                if (rejectedCount === 0) playApprovalChime(audio);
                else playRejectionCue(audio);
            }
        };
        const poll = async () => {
            try {
                const entries = await getTeamAudit(projectId);
                if (!active) return;
                setAudit(entries);
                const invitationResponses = entries.filter((entry) =>
                    entry.eventType === "INVITATION_ACCEPTED" || entry.eventType === "INVITATION_REJECTED");
                if (!initialized) {
                    initialized = true;
                    invitationResponses.forEach((entry) => {
                        ownerEventIds.current.add(entry.id);
                    });
                    notifyOwner(invitationResponses.filter((entry) =>
                        Date.now() - Date.parse(entry.createdAt) < 120_000));
                    return;
                }
                const newResponses = invitationResponses.filter((entry) => {
                    if (ownerEventIds.current.has(entry.id)) return false;
                    ownerEventIds.current.add(entry.id);
                    return true;
                });
                notifyOwner(newResponses);
            } catch {
                // The normal access-history load remains available if a background refresh fails.
            }
        };

        void poll();
        const interval = window.setInterval(() => { void poll(); }, 12_000);
        return () => {
            active = false;
            window.clearInterval(interval);
        };
    }, [owner, presentNotice, projectId, user?.id]);

    const transferCandidates = useMemo(
        () => members.filter((member) => member.userId !== user?.id),
        [members, user?.id],
    );

    return (
        <section className="team-page">
            <header className="page-heading">
                <div>
                    <p className="eyebrow">PROJECT SETTINGS</p>
                    <h1>Team &amp; Access</h1>
                    <p>Manage membership and project roles.</p>
                </div>
                <select
                    aria-label="Project"
                    value={projectId}
                    disabled={projectsLoading || projects.length === 0}
                    onChange={(event) => setParams({ projectId: event.target.value })}
                >
                    {projects.map((project) => <option key={project.id} value={project.id}>{project.name}</option>)}
                </select>
            </header>
            {error && <p role="alert" className="page-error">{error}</p>}
            {notice && <div role={notice.tone === "error" ? "alert" : "status"}
                aria-live={notice.tone === "error" ? "assertive" : "polite"}
                className={`adversarial-toast-stack${notice.tone === "success" ? "" : ` adversarial-toast-stack--${notice.tone}`}`}>
                {notice.tone === "success" ? <Check size={17}/> : <CircleAlert size={17}/>}
                <span>{notice.message}</span>
                <button type="button" aria-label="Dismiss notification" onClick={() => setNotice(null)}><X size={15}/></button>
            </div>}

            {projectsLoading || teamLoading ? (
                <section className="team-loading-skeleton" role="status" aria-label="Loading team access">
                    <Skeleton width={112} height={15} />
                    {[0, 1, 2, 3].map((item) => (
                        <div className="team-loading-skeleton__row" key={item}>
                            <Skeleton width={38} height={38} />
                            <div className="team-loading-skeleton__identity">
                                <Skeleton width="42%" height={11} />
                                <Skeleton width="64%" height={9} />
                            </div>
                            <Skeleton width={82} height={25} />
                        </div>
                    ))}
                </section>
            ) : (
                <>
                    <section className="team-section">
                        <h2>Invites for You <span>{receivedInvites.filter((invitation) => invitation.status === "PENDING").length}</span></h2>
                        {receivedInvitesLoading ? (
                            <p className="muted" role="status">Loading your invitations…</p>
                        ) : receivedInvites.length ? receivedInvites.map((invitation) => (
                            <article className="team-row" key={invitation.id}>
                                <div>
                                    <strong>{invitation.projectName}</strong>
                                    <small>From {invitation.invitedBy} · {roleLabel[invitation.role]} · invited {formatIstDateTime(invitation.createdAt)} · expires {formatIstDate(invitation.expiresAt)}</small>
                                </div>
                                <span className="role-pill">{invitation.status.toLowerCase()}</span>
                                {invitation.status === "PENDING" && <>
                                    <button className="primary-button" type="button" disabled={actingOnInvite === invitation.id}
                                        onClick={() => void respondToInvitation(invitation, "accept")}>
                                        {actingOnInvite === invitation.id ? "Please wait…" : "Accept"}
                                    </button>
                                    <button className="secondary-button" type="button" disabled={actingOnInvite === invitation.id}
                                        onClick={() => void respondToInvitation(invitation, "reject")}>Decline</button>
                                </>}
                            </article>
                        )) : <p className="muted">No invitations for your email right now.</p>}
                    </section>

                    {!projectId && projects.length === 0 && <p className="muted">Accept an invitation to get started with a project.</p>}

                    {projectId && <>
                    <section className="team-section">
                        <h2>Members <span>{members.length}</span></h2>
                        {members.map((member) => {
                            const displayName = member.displayName || member.email;
                            const canEditRole = (owner && member.role !== "OWNER")
                                || (manager && (member.role === "DEVELOPER" || member.role === "VIEWER"));
                            const canRemove = canManage && member.role !== "OWNER"
                                && !(manager && member.role === "PROJECT_MANAGER");
                            return (
                                <article className="team-member" key={member.userId}>
                                    <AnimalAvatar
                                        className="team-avatar"
                                        identity={member.userId}
                                        animalIndex={animalAvatarAssignments.get(member.userId)}
                                        name={displayName}
                                    />
                                    <div className="team-member__identity">
                                        <strong>{displayName}</strong>
                                        <small>{member.email}</small>
                                    </div>
                                    {canEditRole ? (
                                        <select
                                            aria-label={`Role for ${displayName}`}
                                            value={member.role}
                                            onChange={(event) => void doAction(() => updateTeamRole(
                                                projectId,
                                                member.userId,
                                                event.target.value as ProjectRole,
                                            ), "Member role updated.")}
                                        >
                                            {(owner
                                                ? ["PROJECT_MANAGER", "DEVELOPER", "VIEWER"]
                                                : ["DEVELOPER", "VIEWER"] as ProjectRole[]).map((item) => (
                                                <option key={item} value={item}>{roleLabel[item as ProjectRole]}</option>
                                            ))}
                                        </select>
                                    ) : <span className="role-pill">{roleLabel[member.role]}</span>}
                                    {canRemove && (
                                        <button
                                            className="icon-button"
                                            title="Remove member"
                                            onClick={() => void doAction(
                                                () => removeTeamMember(projectId, member.userId),
                                                "Member removed.",
                                            )}
                                        >
                                            <UserMinus size={17} />
                                        </button>
                                    )}
                                </article>
                            );
                        })}
                    </section>

                    {canManage && (
                        <section className="team-section">
                            <h2>Invite someone</h2>
                            <form className="team-invite-form" onSubmit={async (event) => {
                                event.preventDefault();
                                setSendingInvitation(true);
                                const result = await doAction(
                                    () => inviteTeamMember(projectId, email, roleSelection),
                                    "Invitation email sent.",
                                );
                                if (result) {
                                    setEmail("");
                                }
                                setSendingInvitation(false);
                            }}>
                                <label>Email address<input required type="email" value={email} onChange={(event) => setEmail(event.target.value)} placeholder="name@example.com" /></label>
                                <label>Project role<select value={roleSelection} onChange={(event) => setRole(event.target.value as ProjectRole)}>{choices.map((item) => <option key={item} value={item}>{roleLabel[item]}</option>)}</select></label>
                                <button className="primary-button" disabled={sendingInvitation}><UserPlus size={16} /> {sendingInvitation ? "Sending…" : "Send invitation"}</button>
                            </form>
                            <p className="muted">An email with a secure invitation link will be sent. Invitations expire after seven days.</p>
                        </section>
                    )}

                    {canManage && (
                        <section className="team-section">
                            <h2>Invitations</h2>
                            {invites.map((invitation) => (
                                <article className="team-row" key={invitation.id}>
                                    <div><strong>{invitation.email}</strong><small>{roleLabel[invitation.role]} · invited {formatIstDateTime(invitation.createdAt)} · expires {formatIstDate(invitation.expiresAt)}</small></div>
                                    <span className="role-pill">{invitation.status.toLowerCase()}</span>
                                    {(invitation.status === "PENDING" || invitation.status === "EXPIRED") && <button className="secondary-button" type="button" disabled={resendingInvitationId === invitation.id} onClick={() => void resendInvitation(invitation.id)}>{resendingInvitationId === invitation.id ? "Sending…" : "Resend"}</button>}
                                    {invitation.status === "PENDING" && <button className="icon-button" type="button" title="Revoke invitation" onClick={() => void doAction(() => revokeTeamInvitation(projectId, invitation.id), "Invitation revoked.")}>Revoke</button>}
                                </article>
                            ))}
                            {!invites.length && <p className="muted">No invitations yet.</p>}
                        </section>
                    )}

                    {owner && (
                        <section className="team-section">
                            <h2><Crown size={18} /> Transfer ownership</h2>
                            <p className="muted">The selected member must accept the transfer. You will become a Project Manager.</p>
                            <div className="team-invite-form">
                                <label>Existing member<select id="owner-transfer-target" defaultValue="">{transferCandidates.map((member) => <option key={member.userId} value={member.userId}>{member.displayName || member.email} · {roleLabel[member.role]}</option>)}</select></label>
                                <button className="secondary-button" onClick={async () => {
                                    const target = (document.getElementById("owner-transfer-target") as HTMLSelectElement | null)?.value;
                                    if (!target) return;
                                    const result = await doAction(() => inviteOwnershipTransfer(projectId, target));
                                    if (result && typeof result === "object" && "acceptanceUrl" in result) {
                                        await copy(String((result as { acceptanceUrl: string }).acceptanceUrl));
                                    }
                                }}>Create transfer link <Copy size={15} /></button>
                            </div>
                        </section>
                    )}

                    {!owner && me && <button className="secondary-button" onClick={() => void doAction(() => leaveProject(projectId), "You left the project.")}><LogOut size={16} /> Leave project</button>}

                    {canManage && (
                        <section className="team-section">
                            <h2>Access history</h2>
                            {audit.slice(0, 12).map((entry) => (
                                <article className="team-row" key={entry.id}>
                                    <div><strong>{formatHumanLabel(entry.eventType)}</strong><small>{entry.actor} · {entry.subject}{entry.details ? ` · ${entry.details}` : ""}</small></div>
                                    <time>{formatIstDateTime(entry.createdAt)}</time>
                                </article>
                            ))}
                        </section>
                    )}
                    </>}
                </>
            )}
        </section>
    );
}
export default TeamAccessPage;
