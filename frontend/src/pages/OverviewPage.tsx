import { ArrowRight, FileText, Network, Radar } from "lucide-react";
import "./OverviewPage.css";

const modules = [
    {
        icon: FileText,
        title: "AI Requirements Intelligence",
        description:
            "Extract requirements, identify ambiguity, and uncover missing decisions.",
        path: "Project Brief",
    },
    {
        icon: Network,
        title: "Requirement Provenance",
        description:
            "Trace every requirement back to its source, clarification, and approval.",
        path: "Provenance Graph",
    },
    {
        icon: Radar,
        title: "Scope Drift Radar",
        description:
            "Detect changes in client requests and understand their impact.",
        path: "Scope Drift",
    },
];

function OverviewPage() {
    return (
        <div className="overview-page">
            <section className="welcome-section">
                <div>
                    <p className="eyebrow">YOUR PROJECT WORKSPACE</p>
                    <h1>Turn vague requests into clear briefs.</h1>
                    <p className="welcome-description">
                        Understand what clients actually need before committing to what
                        you'll build.
                    </p>
                </div>
            </section>

            <section className="modules-section">
                <div className="section-heading">
                    <div>
                        <h2>Your workspace</h2>
                        <p>Everything you need to establish project clarity.</p>
                    </div>
                </div>

                <div className="module-grid">
                    {modules.map(({ icon: Icon, title, description, path }) => (
                        <article className="module-card" key={title}>
                            <div className="module-icon">
                                <Icon size={21} />
                            </div>

                            <h3>{title}</h3>
                            <p>{description}</p>

                            <div className="module-footer">
                                <span>{path}</span>
                                <ArrowRight size={17} />
                            </div>
                        </article>
                    ))}
                </div>
            </section>

            <section className="getting-started">
                <div>
                    <h2>Start with a client request</h2>
                    <p>
                        Paste an informal project request and let BriefReady turn it into
                        an evidence-backed project brief.
                    </p>
                </div>
                <span className="coming-soon">Analysis workspace coming next</span>
            </section>
        </div>
    );
}

export default OverviewPage;
