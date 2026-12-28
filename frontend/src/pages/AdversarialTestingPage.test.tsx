// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { cleanup, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import type { AdversarialFinding, AdversarialRun } from "../types/api";
import AdversarialTestingPage from "./AdversarialTestingPage";
import { getAdversarialRuns, getProjects, getTeamMembers } from "../services/projectApi";

vi.mock("../contexts/useAuth", () => ({
    useAuth: () => ({ user: { id: "user-1" } }),
}));
vi.mock("../hooks/useRefetchOnFocus", () => ({ useRefetchOnFocus: () => 0 }));
vi.mock("../services/projectApi", () => ({
    getAdversarialRuns: vi.fn(),
    getProjects: vi.fn(),
    getTeamMembers: vi.fn(),
    getApiErrorMessage: vi.fn(() => "Request failed"),
    resolveAdversarialFindings: vi.fn(),
    retryAdversarialAnalyst: vi.fn(),
    reviewAdversarialFinding: vi.fn(),
    startAdversarialRun: vi.fn(),
}));

const project = {
    id: "project-1",
    name: "Demo project",
    originalRequest: "Build a demo.",
    createdAt: "2026-01-01T00:00:00Z",
    updatedAt: "2026-01-01T00:00:00Z",
};
const member = {
    userId: "user-1",
    email: "owner@example.com",
    displayName: "Owner",
    role: "OWNER" as const,
    joinedAt: "2026-01-01T00:00:00Z",
};

describe("AdversarialTestingPage analyst outcomes", () => {
    beforeEach(() => {
        vi.mocked(getProjects).mockResolvedValue([project]);
        vi.mocked(getTeamMembers).mockResolvedValue([member]);
        localStorage.clear();
    });

    afterEach(() => cleanup());

    function makeRun(analysts: AdversarialRun["analysts"], findings: AdversarialFinding[] = []): AdversarialRun {
        return {
            id: "run-1",
            projectId: "project-1",
            status: "COMPLETED",
            contentHash: "0123456789abcdef",
            createdAt: "2026-01-01T00:00:00Z",
            startedAt: "2026-01-01T00:00:00Z",
            completedAt: "2026-01-01T00:01:00Z",
            failureMessage: null,
            stale: false,
            staleReason: null,
            staleAt: null,
            analysts,
            findings,
        };
    }

    function renderRun(analysts: AdversarialRun["analysts"], findings: AdversarialFinding[] = []) {
        vi.mocked(getAdversarialRuns).mockResolvedValue([makeRun(analysts, findings)]);
        return render(<MemoryRouter initialEntries={["/?projectId=project-1"]}>
            <Routes><Route path="/" element={<AdversarialTestingPage />} /></Routes>
        </MemoryRouter>);
    }

    it("shows successful completion and explanation for a completed analyst with no findings", async () => {
        renderRun([{
            analyst: "SECURITY",
            status: "COMPLETED",
            attempts: 1,
            failureMessage: null,
            retryHistory: "[]",
            startedAt: "2026-01-01T00:00:00Z",
            completedAt: "2026-01-01T00:01:00Z",
        }]);

        expect(await screen.findByText("No issues found")).toBeTruthy();
        expect(screen.getByText("Analysis completed")).toBeTruthy();
        expect(screen.getByText("The analyst completed its assessment but did not identify any actionable issues in this brief.")).toBeTruthy();
        expect(screen.getByText("Security")).toBeTruthy();
    });

    it("keeps findings visible when an analyst completes with findings", async () => {
        const finding: AdversarialFinding = {
            id: "finding-1",
            runId: "run-1",
            analyst: "SECURITY",
            analysts: ["SECURITY"],
            title: "Access boundaries",
            failureScenario: "A user may access another account.",
            affectedRequirementIds: [],
            severity: "HIGH",
            likelihood: "MEDIUM",
            confidence: 0.9,
            priority: "HIGH",
            riskBasis: "CONDITIONAL",
            assumptions: [],
            openQuestions: [],
            suggestedMitigation: "Enforce access checks.",
            reviewStatus: "PENDING",
            resolution: null,
            createdAt: "2026-01-01T00:00:00Z",
            resolutionBriefVersionId: null,
            resolutionActorUserId: null,
            resolutionAt: null,
        };
        renderRun([{
            analyst: "SECURITY",
            status: "COMPLETED",
            attempts: 1,
            failureMessage: null,
            retryHistory: "[]",
            startedAt: "2026-01-01T00:00:00Z",
            completedAt: "2026-01-01T00:01:00Z",
        }], [finding]);

        expect(await screen.findByText("Access boundaries")).toBeTruthy();
        expect(screen.queryByText("No issues found")).toBeNull();
    });

    it("keeps a failed analyst in an error state without showing successful completion", async () => {
        renderRun([{
            analyst: "SECURITY",
            status: "FAILED",
            attempts: 1,
            failureMessage: "Analyst execution failed; retry is available.",
            retryHistory: "[]",
            startedAt: "2026-01-01T00:00:00Z",
            completedAt: "2026-01-01T00:01:00Z",
        }, {
            analyst: "EDGE_CASE",
            status: "COMPLETED",
            attempts: 1,
            failureMessage: null,
            retryHistory: "[]",
            startedAt: "2026-01-01T00:00:00Z",
            completedAt: "2026-01-01T00:01:00Z",
        }]);

        await waitFor(() => expect(screen.getByText("Analyst execution failed; retry is available.")).toBeTruthy());
        expect(screen.getByText("Failed")).toBeTruthy();
        expect(screen.getByText("Analysis completed")).toBeTruthy();
        const failedCard = screen.getByText("Security").closest(".analyst-card");
        expect(failedCard?.textContent).not.toContain("No issues found");
        expect(screen.getByText("No issues found")).toBeTruthy();
    });
});