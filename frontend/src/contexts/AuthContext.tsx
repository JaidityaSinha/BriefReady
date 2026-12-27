import {
    useCallback,
    useEffect,
    useMemo,
    useState,
    type ReactNode,
} from "react";
import { AuthContext } from "./auth-context";
import {
    getCurrentUser,
    loginAccount,
    logoutAccount,
    registerAccount,
    type UserIdentity,
} from "../services/authApi";
import { getAccessToken, setAccessToken } from "../services/apiClient";

export function AuthProvider({ children }: { children: ReactNode }) {
    const [user, setUser] = useState<UserIdentity | null>(null);
    const [loading, setLoading] = useState(() => Boolean(getAccessToken()));

    const clearSession = useCallback(() => {
        setAccessToken(null);
        setUser(null);
    }, []);

    useEffect(() => {
        const handleUnauthenticated = () => clearSession();
        window.addEventListener("briefready:unauthenticated", handleUnauthenticated);
        if (!getAccessToken()) {
            return () => window.removeEventListener(
                "briefready:unauthenticated", handleUnauthenticated,
            );
        }

        void getCurrentUser()
            .then(setUser)
            .catch(clearSession)
            .finally(() => setLoading(false));
        return () => window.removeEventListener(
            "briefready:unauthenticated", handleUnauthenticated,
        );
    }, [clearSession]);

    const login = useCallback(async (email: string, password: string) => {
        const response = await loginAccount(email, password);
        setAccessToken(response.accessToken);
        setUser(response.user);
    }, []);

    const register = useCallback(async (
        email: string,
        password: string,
        displayName: string,
    ) => {
        const response = await registerAccount(email, password, displayName);
        setAccessToken(response.accessToken);
        setUser(response.user);
    }, []);

    const logout = useCallback(async () => {
        try {
            if (getAccessToken()) await logoutAccount();
        } finally {
            clearSession();
        }
    }, [clearSession]);

    const value = useMemo(
        () => ({ user, loading, login, register, logout }),
        [user, loading, login, register, logout],
    );
    return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
