import type { PointerEvent, ReactNode } from "react";

interface MagneticProps {
    children: ReactNode;
    className?: string;
}

function Magnetic({ children, className = "" }: MagneticProps) {
    function moveWithPointer(event: PointerEvent<HTMLSpanElement>) {
        if (event.pointerType !== "mouse") return;
        const bounds = event.currentTarget.getBoundingClientRect();
        const x = (event.clientX - bounds.left - bounds.width / 2) * 0.06;
        const y = (event.clientY - bounds.top - bounds.height / 2) * 0.08;
        event.currentTarget.style.setProperty("--magnet-x", `${x}px`);
        event.currentTarget.style.setProperty("--magnet-y", `${y}px`);
    }

    function resetPosition(event: PointerEvent<HTMLSpanElement>) {
        event.currentTarget.style.setProperty("--magnet-x", "0px");
        event.currentTarget.style.setProperty("--magnet-y", "0px");
    }

    return (
        <span
            className={`magnetic-wrap ${className}`.trim()}
            onPointerMove={moveWithPointer}
            onPointerLeave={resetPosition}
        >
            {children}
        </span>
    );
}

export default Magnetic;
