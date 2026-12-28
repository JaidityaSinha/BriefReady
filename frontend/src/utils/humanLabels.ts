const knownLabels: Record<string, string> = {
    EDGE_CASE_ANALYST: "Edge Case Analyst",
    EDGE_CASE: "Edge Case",
    SECURITY_ANALYST: "Security Analyst",
    SECURITY: "Security",
    FEASIBILITY_ANALYST: "Feasibility Analyst",
    FEASIBILITY: "Feasibility",
    FAILURE_ANALYST: "Failure Analyst",
    FAILURE: "Failure",
};

export function formatHumanLabel(identifier: string): string {
    const knownLabel = knownLabels[identifier];
    if (knownLabel) return knownLabel;
    if (!identifier.includes("_")) {
        return /^[A-Z][A-Z0-9]*$/.test(identifier)
            ? identifier.charAt(0) + identifier.slice(1).toLowerCase()
            : identifier;
    }

    return identifier.toLowerCase().split("_").filter(Boolean)
        .map((word) => word.charAt(0).toUpperCase() + word.slice(1)).join(" ");
}

export function formatRelationshipLabel(identifier: string): string {
    if (identifier === "RESPONDED_TO") return "responded by";
    return formatHumanLabel(identifier);
}