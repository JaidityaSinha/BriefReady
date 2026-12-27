import { useEffect, useMemo, useState } from "react";
import { Copy, UserMinus, UserPlus, Crown, LogOut } from "lucide-react";
import { useSearchParams } from "react-router-dom";
import { useAuth } from "../contexts/useAuth";
import AnimalAvatar from "../components/ui/AnimalAvatar";
import Skeleton from "../components/ui/Skeleton";
import { getApiErrorMessage, getProjects, getTeamAudit, getTeamInvitations, getTeamMembers, inviteOwnershipTransfer, inviteTeamMember, leaveProject, removeTeamMember, revokeTeamInvitation, updateTeamRole } from "../services/projectApi";
import type { ProjectRole, ProjectSummary, TeamAuditEntry, TeamInvitation, TeamMember } from "../types/api";
import { formatIstDate, formatIstDateTime } from "../utils/dateTime";

const roleLabel: Record<ProjectRole, string> = {
    OWNER: "Owner",
    PROJECT_MANAGER: "Project Manager",
    DEVELOPER: "Developer",
    VIEWER: "Viewer",
};

function TeamAccessPage() {
    const { user } = useAuth();
    const [params, setParams] = useSearchParams();
    const projectId = params.get("projectId") ?? "";
    const [projects, setProjects] = useState<ProjectSummary[]>([]);
    const [projectsLoaded, setProjectsLoaded] = useState(false);
    const [members, setMembers] = useState<TeamMember[]>([]);
    const [invites, setInvites] = useState<TeamInvitation[]>([]);
    const [audit, setAudit] = useState<TeamAuditEntry[]>([]);
    const [loadedTeamProjectId, setLoadedTeamProjectId] = useState<string | null>(null);
    const [email, setEmail] = useState("");
    const [role, setRole] = useState<ProjectRole>("DEVELOPER");
    const [error, setError] = useState("");
    const [notice, setNotice] = useState("");
    const projectsLoading = !projectsLoaded;
    const teamLoading = Boolean(projectId && loadedTeamProjectId !== projectId);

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
    }, [setParams]);

    useEffect(() => {
        if (!projectId) return;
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
    }, [projectId, user?.id]);

    const me = members.find((member) => member.userId === user?.id);
    const owner = me?.role === "OWNER";
    const manager = me?.role === "PROJECT_MANAGER";
    const canManage = owner || manager;
    const choices = owner
        ? ["PROJECT_MANAGER", "DEVELOPER", "VIEWER"] as ProjectRole[]
        : ["DEVELOPER", "VIEWER"] as ProjectRole[];
    const roleSelection = choices.includes(role) ? role : choices[0];

    const doAction = async (action: () => Promise<unknown>, message?: string) => {
        try {
            setError("");
            const result = await action();
            if (projectId) await reload(projectId);
            if (message) setNotice(message);
            return result;
        } catch (reason: unknown) {
            setError(getApiErrorMessage(reason));
            return null;
        }
    };

    const copy = async (text: string) => {
        await navigator.clipboard.writeText(text);
        setNotice("Link copied.");
    };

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
            {notice && <p role="status" className="team-notice">{notice}</p>}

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
                                            ))}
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
                                const result = await doAction(
                                    () => inviteTeamMember(projectId, email, roleSelection),
                                    "Invitation created.",
                                );
                                if (result && typeof result === "object" && "acceptanceUrl" in result) {
                                    await copy(String((result as { acceptanceUrl: string }).acceptanceUrl));
                                }
                                setEmail("");
                            }}>
                                <label>Email address<input required type="email" value={email} onChange={(event) => setEmail(event.target.value)} placeholder="name@example.com" /></label>
                                <label>Project role<select value={roleSelection} onChange={(event) => setRole(event.target.value as ProjectRole)}>{choices.map((item) => <option key={item} value={item}>{roleLabel[item]}</option>)}</select></label>
                                <button className="primary-button"><UserPlus size={16} /> Create invitation</button>
                            </form>
                            <p className="muted">The invitation link is copied after it is created. It expires after seven days.</p>
                        </section>
                    )}

                    {canManage && (
                        <section className="team-section">
                            <h2>Pending invitations</h2>
                            {invites.filter((invitation) => invitation.status === "PENDING").map((invitation) => (
                                <article className="team-row" key={invitation.id}>
                                    <div><strong>{invitation.email}</strong><small>{roleLabel[invitation.role]} · expires {formatIstDate(invitation.expiresAt)}</small></div>
                                    <span className="role-pill">Pending</span>
                                    <button className="icon-button" title="Revoke invitation" onClick={() => void doAction(() => revokeTeamInvitation(projectId, invitation.id), "Invitation revoked.")}>Revoke</button>
                                </article>
                            ))}
                            {!invites.some((invitation) => invitation.status === "PENDING") && <p className="muted">No pending invitations.</p>}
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
                                    <div><strong>{entry.eventType.replaceAll("_", " ")}</strong><small>{entry.actor} · {entry.subject}{entry.details ? ` · ${entry.details}` : ""}</small></div>
                                    <time>{formatIstDateTime(entry.createdAt)}</time>
                                </article>
                            ))}
                        </section>
                    )}
                </>
            )}
        </section>
    );
}
export default TeamAccessPage;
