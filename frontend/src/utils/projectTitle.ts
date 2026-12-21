export function shortProjectTitle(title: string): string {
    const words = title.trim().split(/\s+/).filter(Boolean);
    if (words.length <= 10) return title;
    return `${words.slice(0, 10).join(" ")}...`;
}
