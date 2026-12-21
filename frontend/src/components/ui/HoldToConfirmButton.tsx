import {
    useEffect,
    useId,
    useRef,
    useState,
    type CSSProperties,
    type KeyboardEvent,
    type MouseEvent,
} from "react";
import { LoaderCircle, Trash2 } from "lucide-react";
import "./HoldToConfirmButton.css";

interface HoldToConfirmButtonProps {
    onConfirm: () => void | Promise<void>;
    disabled?: boolean;
    busy?: boolean;
    className?: string;
    itemName?: string;
}

const HOLD_DURATION_MS = 1200;

function HoldToConfirmButton({
    onConfirm,
    disabled = false,
    busy = false,
    className = "",
    itemName = "this project",
}: HoldToConfirmButtonProps) {
    const [holding, setHolding] = useState(false);
    const [progress, setProgress] = useState(0);
    const helpId = useId();
    const timer = useRef<number | null>(null);
    const progressTimer = useRef<number | null>(null);
    const keyboardPressActive = useRef(false);
    const completed = useRef(false);

    function cancelHold() {
        if (completed.current) return;
        if (timer.current !== null) {
            window.clearTimeout(timer.current);
            timer.current = null;
        }
        if (progressTimer.current !== null) {
            window.clearInterval(progressTimer.current);
            progressTimer.current = null;
        }
        setHolding(false);
        setProgress(0);
    }

    function beginHold() {
        if (disabled || timer.current !== null) return;
        completed.current = false;
        const startedAt = Date.now();
        setHolding(true);
        setProgress(0);
        progressTimer.current = window.setInterval(() => {
            setProgress(Math.min(
                ((Date.now() - startedAt) / HOLD_DURATION_MS) * 100,
                99,
            ));
        }, 16);
        timer.current = window.setTimeout(() => {
            timer.current = null;
            completed.current = true;
            if (progressTimer.current !== null) {
                window.clearInterval(progressTimer.current);
                progressTimer.current = null;
            }
            setHolding(false);
            setProgress(100);
            void onConfirm();
        }, HOLD_DURATION_MS);
    }

    function handleClick(event: MouseEvent<HTMLButtonElement>) {
        if (
            event.detail === 0
            && !keyboardPressActive.current
            && !disabled
        ) {
            void onConfirm();
        }
    }

    function handleKeyDown(event: KeyboardEvent<HTMLButtonElement>) {
        if (event.key !== " " && event.key !== "Enter") return;
        event.preventDefault();
        if (!event.repeat) {
            keyboardPressActive.current = true;
            beginHold();
        }
    }

    function handleKeyUp(event: KeyboardEvent<HTMLButtonElement>) {
        if (event.key !== " " && event.key !== "Enter") return;
        event.preventDefault();
        cancelHold();
        window.setTimeout(() => {
            keyboardPressActive.current = false;
        }, 0);
    }

    useEffect(() => () => {
        if (timer.current !== null) window.clearTimeout(timer.current);
        if (progressTimer.current !== null) {
            window.clearInterval(progressTimer.current);
        }
    }, []);

    const visibleProgress = holding || busy ? progress : 0;
    return (
        <button
            className={`hold-confirm ${holding ? "hold-confirm--holding" : ""} ${busy ? "hold-confirm--busy" : ""} ${className}`.trim()}
            type="button"
            aria-label={busy
                ? "Deleting project"
                : holding
                    ? `Release to cancel deleting ${itemName}`
                    : `Press and keep holding until the button fills to delete ${itemName}`}
            aria-describedby={helpId}
            disabled={disabled || busy}
            style={{
                "--hold-progress": `${visibleProgress / 100}`,
            } as CSSProperties & { "--hold-progress": string }}
            onPointerDown={(event) => {
                if (event.button !== 0) return;
                event.currentTarget.setPointerCapture(event.pointerId);
                beginHold();
            }}
            onPointerUp={cancelHold}
            onPointerCancel={cancelHold}
            onLostPointerCapture={cancelHold}
            onPointerMove={(event) => {
                if (!holding) return;
                const bounds = event.currentTarget.getBoundingClientRect();
                if (
                    event.clientX < bounds.left
                    || event.clientX > bounds.right
                    || event.clientY < bounds.top
                    || event.clientY > bounds.bottom
                ) {
                    cancelHold();
                }
            }}
            onKeyDown={handleKeyDown}
            onKeyUp={handleKeyUp}
            onBlur={cancelHold}
            onClick={handleClick}
            onContextMenu={(event) => event.preventDefault()}
        >
            <span className="hold-confirm__fill" aria-hidden="true" />
            <span className="hold-confirm__content">
                {busy
                    ? <LoaderCircle size={14} className="hold-confirm__spinner" />
                    : <Trash2 size={14} />}
                <span>
                    {busy
                        ? "Deleting…"
                        : "Confirm delete"}
                </span>
            </span>
            <span
                className="sr-only"
                role="progressbar"
                aria-label="Deletion confirmation progress"
                aria-valuemin={0}
                aria-valuemax={100}
                aria-valuenow={Math.round(visibleProgress)}
                aria-valuetext={holding
                    ? `${Math.round(visibleProgress)} percent; release to cancel`
                    : busy ? "Confirmed" : "Not started"}
            />
            <span className="hold-confirm__hint" aria-hidden="true">
                {busy
                    ? "Please wait"
                    : holding ? "Release to cancel" : "Press and keep down"}
            </span>
            <span id={helpId} className="sr-only">
                Press and keep the button down until the red fill covers the button to delete
                {` ${itemName}`}. Releasing before it fills cancels deletion.
            </span>
        </button>
    );
}

export default HoldToConfirmButton;
