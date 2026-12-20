import {
    LayoutDashboard,
    Network,
    FileText,
    Search,
    Settings,
    Plus,
    Bell,
    ChevronDown,
} from "lucide-react";
import { NavLink, Outlet } from "react-router-dom";
import "./AppLayout.css";

const navigation = [
    { label: "Overview", path: "/", icon: LayoutDashboard },
    { label: "Project Brief", path: "/brief", icon: FileText },
    { label: "Provenance Graph", path: "/graph", icon: Network },
    { label: "Scope Drift", path: "/scope-drift", icon: Search },
];

function AppLayout() {
    return (
        <div className="app-layout">
            <aside className="sidebar">
                <div className="brand">
                    <div className="brand-icon">B</div>
                    <span>BriefReady</span>
                </div>

                <button className="new-project-button">
                    <Plus size={18} />
                    <span>New project</span>
                </button>

                <p className="nav-heading">WORKSPACE</p>

                <nav className="sidebar-nav">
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
                            <span>{label}</span>
                        </NavLink>
                    ))}
                </nav>

                <div className="sidebar-bottom">
                    <NavLink to="/settings" className="nav-link">
                        <Settings size={18} />
                        <span>Settings</span>
                    </NavLink>
                </div>
            </aside>

            <div className="main-area">
                <header className="topbar">
                    <div className="breadcrumb">Workspace / Overview</div>

                    <div className="topbar-actions">
                        <button className="icon-button" aria-label="Notifications">
                            <Bell size={19} />
                        </button>

                        <button className="profile-button">
                            <div className="avatar">J</div>
                            <span>My Workspace</span>
                            <ChevronDown size={16} />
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
