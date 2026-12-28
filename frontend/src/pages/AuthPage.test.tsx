// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import AuthPage from "./AuthPage";

const auth = vi.hoisted(() => ({ login: vi.fn(), register: vi.fn() }));

vi.mock("../contexts/useAuth", () => ({
    useAuth: () => ({ user: null, login: auth.login, register: auth.register }),
}));

describe("AuthPage demo access", () => {
    const writeText = vi.fn();

    beforeEach(() => {
        auth.login.mockReset();
        auth.register.mockReset();
        writeText.mockReset().mockResolvedValue(undefined);
        document.documentElement.dataset.theme = "light";
        Object.defineProperty(window, "matchMedia", {
            configurable: true,
            value: vi.fn().mockImplementation((media: string) => ({
                matches: media === "(prefers-reduced-motion: reduce)",
                media,
                onchange: null,
                addListener: vi.fn(),
                removeListener: vi.fn(),
                addEventListener: vi.fn(),
                removeEventListener: vi.fn(),
                dispatchEvent: vi.fn(),
            })),
        });
        Object.defineProperty(navigator, "clipboard", {
            configurable: true,
            value: { writeText },
        });
    });

    afterEach(() => cleanup());

    function renderAuthPage() {
        return render(<MemoryRouter><AuthPage /></MemoryRouter>);
    }

    it("shows credentials on login without pre-filling the form", () => {
        renderAuthPage();

        expect(screen.getByText("HACKATHON DEMO")).toBeTruthy();
        expect(screen.getByText("Hackathon Demo Credentials")).toBeTruthy();
        expect(screen.getByText("demo123@gmail.com")).toBeTruthy();
        expect(screen.getByText("demo12345678")).toBeTruthy();
        expect(screen.getByLabelText("Email")).toHaveProperty("value", "");
        expect(screen.getByLabelText("Password")).toHaveProperty("value", "");
    });

    it("copies both credentials and announces successful copies", async () => {
        renderAuthPage();

        fireEvent.click(screen.getByRole("button", { name: "Copy email" }));
        await waitFor(() => expect(writeText).toHaveBeenLastCalledWith("demo123@gmail.com"));
        expect(screen.getByRole("status").textContent).toBe("Email copied to clipboard.");

        fireEvent.click(screen.getByRole("button", { name: "Copy password" }));
        await waitFor(() => expect(writeText).toHaveBeenLastCalledWith("demo12345678"));
        expect(screen.getByRole("status").textContent).toBe("Password copied to clipboard.");
    });

    it("keeps the demo panel available in dark mode and leaves registration intact", () => {
        renderAuthPage();
        fireEvent.click(screen.getByRole("button", { name: "Switch to dark mode" }));
        expect(document.documentElement.dataset.theme).toBe("dark");
        expect(screen.getByText("Hackathon Demo Credentials")).toBeTruthy();

        fireEvent.click(screen.getByRole("button", { name: "Create an account" }));
        expect(screen.getByLabelText("Name")).toBeTruthy();
        expect(screen.queryByText("Hackathon Demo Credentials")).toBeNull();
        expect(auth.login).not.toHaveBeenCalled();
        expect(auth.register).not.toHaveBeenCalled();
    });
});