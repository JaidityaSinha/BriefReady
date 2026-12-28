import { useEffect, useState } from "react";

export function useRefetchOnFocus(): number {
    const [refreshVersion, setRefreshVersion] = useState(0);

    useEffect(() => {
        let lastRefreshAt = 0;
        const refresh = () => {
            if (document.visibilityState !== "visible") return;
            const now = Date.now();
            if (now - lastRefreshAt < 250) return;
            lastRefreshAt = now;
            setRefreshVersion((current) => current + 1);
        };

        window.addEventListener("focus", refresh);
        document.addEventListener("visibilitychange", refresh);
        return () => {
            window.removeEventListener("focus", refresh);
            document.removeEventListener("visibilitychange", refresh);
        };
    }, []);

    return refreshVersion;
}