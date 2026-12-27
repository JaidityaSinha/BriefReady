import api from "./apiClient";

export interface UserIdentity {
    id: string;
    email: string;
    displayName: string;
}

export interface AuthResponse {
    accessToken: string;
    tokenType: "Bearer";
    expiresAt: string;
    user: UserIdentity;
}

export async function registerAccount(
    email: string,
    password: string,
    displayName: string,
): Promise<AuthResponse> {
    const response = await api.post<AuthResponse>("/auth/register", {
        email,
        password,
        displayName,
    });
    return response.data;
}

export async function loginAccount(
    email: string,
    password: string,
): Promise<AuthResponse> {
    const response = await api.post<AuthResponse>("/auth/login", {
        email,
        password,
    });
    return response.data;
}

export async function getCurrentUser(): Promise<UserIdentity> {
    const response = await api.get<UserIdentity>("/auth/me");
    return response.data;
}

export async function logoutAccount(): Promise<void> {
    await api.post("/auth/logout");
}
