import type { CSSProperties } from "react";

interface SkeletonProps {
    className?: string;
    width?: CSSProperties["width"];
    height?: CSSProperties["height"];
}

function Skeleton({ className = "", width, height }: SkeletonProps) {
    return (
        <span
            aria-hidden="true"
            className={`skeleton ${className}`.trim()}
            style={{ width, height }}
        />
    );
}

export default Skeleton;
