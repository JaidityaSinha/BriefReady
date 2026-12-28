import axios from "axios";

const api = axios.create({
    baseURL: import.meta.env.VITE_API_BASE_URL ?? "http://localhost:8080/api/v1",
    timeout: 15000,
});

const TOKEN_KEY = "briefready-auth-token";
let inMemoryToken: string | null = null;

export function getAccessToken(): string | null {
    try {
        return window.sessionStorage.getItem(TOKEN_KEY) ?? inMemoryToken;
    } catch {
        return inMemoryToken;
    }
}

export function setAccessToken(token: string | null) {
    inMemoryToken = token;
    try {
        if (token) window.sessionStorage.setItem(TOKEN_KEY, token);
        else window.sessionStorage.removeItem(TOKEN_KEY);
    } catch {
        // Keep the token in memory for this page session when storage is blocked.
    }
}

api.interceptors.request.use((config) => {
    if (config.method?.toLowerCase() === "get") {
        config.headers["Cache-Control"] = "no-cache";
    }
    const token = getAccessToken();
    if (token) {
        config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
});

api.interceptors.response.use(
    (response) => response,
    (error: unknown) => {
        if (axios.isAxiosError(error) && error.response?.status === 401) {
            window.dispatchEvent(new Event("briefready:unauthenticated"));
        }
        return Promise.reject(error);
    },
);

export default api;
