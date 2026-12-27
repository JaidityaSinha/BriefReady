const IST_TIME_ZONE = "Asia/Kolkata";
const DATE_ONLY_PATTERN = /^\d{4}-\d{2}-\d{2}$/;
const EXPLICIT_TIME_ZONE_PATTERN = /(?:[zZ]|[+-]\d{2}:?\d{2})$/;

export function apiDateTimeValue(value: string): string {
    const trimmed = value.trim();
    if (!trimmed) return value;

    return DATE_ONLY_PATTERN.test(trimmed)
        ? `${trimmed}T00:00:00Z`
        : EXPLICIT_TIME_ZONE_PATTERN.test(trimmed) ? trimmed : `${trimmed}Z`;
}

export function parseApiDate(value: string): Date | null {
    const normalized = apiDateTimeValue(value);
    const parsed = new Date(normalized);
    return Number.isNaN(parsed.getTime()) ? null : parsed;
}

export function formatIstDateTime(value: string): string {
    const parsed = parseApiDate(value);
    return parsed?.toLocaleString("en-IN", {
        timeZone: IST_TIME_ZONE,
        day: "2-digit",
        month: "short",
        year: "numeric",
        hour: "2-digit",
        minute: "2-digit",
        hourCycle: "h23",
        timeZoneName: "short",
    }) ?? value;
}

export function formatIstDate(value: string): string {
    const parsed = parseApiDate(value);
    return parsed?.toLocaleDateString("en-IN", {
        timeZone: IST_TIME_ZONE,
        day: "2-digit",
        month: "short",
        year: "numeric",
    }) ?? value;
}