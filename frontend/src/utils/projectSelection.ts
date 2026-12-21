const LAST_OPENED_PROJECT_KEY = "briefready-last-opened-project-id";

export function getLastOpenedProjectId(): string | null {
    try {
        return window.localStorage.getItem(LAST_OPENED_PROJECT_KEY);
    } catch (error) {
        console.warn("Could not load the last opened project.", error);
        return null;
    }
}

export function rememberLastOpenedProject(projectId: string): void {
    try {
        window.localStorage.setItem(LAST_OPENED_PROJECT_KEY, projectId);
    } catch (error) {
        console.warn("Could not save the last opened project.", error);
    }
}
