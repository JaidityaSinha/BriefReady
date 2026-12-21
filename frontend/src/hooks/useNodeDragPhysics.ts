import {
    useCallback,
    useEffect,
    useMemo,
    useRef,
    type MutableRefObject,
} from "react";
import type { Node } from "@xyflow/react";

type Point = { x: number; y: number };
type Size = { width: number; height: number };

export interface NodeDragPhysicsOptions<T extends Node> {
    /** Nodes as currently rendered. */
    nodes: T[];
    /** Writes positions for nodes that were pushed by a collision. */
    setNodes: (updater: (nodes: T[]) => T[]) => void;
    /** Used until React Flow has measured a node. */
    fallbackSize: (node: T) => Size;
    /** Called once motion has come to rest, with the final positions. */
    onSettled: (positions: Map<string, Point>) => void;
    /** When this changes (for example, a new layout), in-flight motion is discarded. */
    resetKey: unknown;
}

export interface NodeDragPhysics {
    dragStart: (nodes: Node[]) => void;
    drag: (nodes: Node[]) => void;
    dragStop: (nodes: Node[]) => void;
    /** Runs a settle pass for changes made without a pointer, such as keyboard moves. */
    settleSoon: () => void;
    reset: () => void;
    dispose: () => void;
}

interface Body extends Size {
    id: string;
    x: number;
    y: number;
    pinned: boolean;
}

interface Motion extends Point {
    vx: number;
    vy: number;
}

const GAP = 14;                 // breathing room between cards, in px
const PUSH = 0.12;              // share of overlap converted into velocity per frame
const DAMPING = 0.82;           // velocity kept per frame
const REST_SPEED = 0.06;        // px per frame below which motion stops
const MAX_SPEED = 8;            // px per frame
const MAX_SETTLE_FRAMES = 240;  // hard cap on a settle burst after release
const REDUCED_MOTION_QUERY = "(prefers-reduced-motion: reduce)";

function clampSpeed(value: number): number {
    return Math.max(-MAX_SPEED, Math.min(MAX_SPEED, value));
}

/**
 * Engine state lives in refs, not React state, so a running frame never causes
 * a render unless a node actually moved. The loop runs only while nodes are
 * overlapping or moving, and stops on its own when they come to rest.
 */
function createDragPhysics<T extends Node>(
    latest: MutableRefObject<NodeDragPhysicsOptions<T>>,
): NodeDragPhysics {
    const pinned = new Map<string, Point>();  // grabbed or just-released nodes: never displaced
    const motion = new Map<string, Motion>(); // nodes pushed by collisions
    let dragging = false;
    let reduceMotion = false;
    let frameId: number | null = null;
    let framesRun = 0;

    function sizeOf(node: T): Size {
        const measured = node.measured;
        if (measured?.width && measured.height) {
            return { width: measured.width, height: measured.height };
        }
        return latest.current.fallbackSize(node);
    }

    function nudge(body: Body, alongX: boolean, impulse: number) {
        if (body.pinned || impulse === 0) return;
        let state = motion.get(body.id);
        if (!state) {
            state = { x: body.x, y: body.y, vx: 0, vy: 0 };
            motion.set(body.id, state);
        }
        if (alongX) state.vx += impulse;
        else state.vy += impulse;
    }

    function schedule() {
        if (frameId === null) {
            frameId = window.requestAnimationFrame(frame);
        }
    }

    function start() {
        if (frameId === null) framesRun = 0;
        schedule();
    }

    function pinNodes(nodes: Node[]) {
        for (const node of nodes) {
            pinned.set(node.id, { x: node.position.x, y: node.position.y });
            motion.delete(node.id);
        }
    }

    function frame() {
        frameId = null;
        framesRun += 1;
        const { nodes, setNodes, onSettled } = latest.current;

        const bodies: Body[] = nodes.map((node) => {
            const pin = pinned.get(node.id);
            const state = pin ?? motion.get(node.id) ?? node.position;
            return {
                id: node.id,
                ...sizeOf(node),
                x: state.x,
                y: state.y,
                pinned: pin !== undefined,
            };
        });

        // Soft collision: pairs whose padded boxes overlap push apart along the
        // axis of least penetration. Pinned nodes stay put; the other side moves.
        let overlapping = false;
        if (!reduceMotion) {
            for (let i = 0; i < bodies.length; i += 1) {
                const a = bodies[i];
                for (let j = i + 1; j < bodies.length; j += 1) {
                    const b = bodies[j];
                    if (a.pinned && b.pinned) continue;

                    const dx = (b.x + b.width / 2) - (a.x + a.width / 2);
                    const dy = (b.y + b.height / 2) - (a.y + a.height / 2);
                    const overlapX = (a.width + b.width) / 2 + GAP - Math.abs(dx);
                    const overlapY = (a.height + b.height) / 2 + GAP - Math.abs(dy);
                    if (overlapX <= 0 || overlapY <= 0) continue;

                    overlapping = true;
                    const alongX = overlapX < overlapY;
                    const depth = alongX ? overlapX : overlapY;
                    const direction = alongX
                        ? Math.sign(dx) || 1
                        : Math.sign(dy) || 1;
                    const shareA = a.pinned ? 0 : b.pinned ? 1 : 0.5;
                    const shareB = b.pinned ? 0 : a.pinned ? 1 : 0.5;
                    nudge(a, alongX, -direction * depth * PUSH * shareA);
                    nudge(b, alongX, direction * depth * PUSH * shareB);
                }
            }
        }

        // Integrate damped velocities for pushed nodes.
        let changed = false;
        let moving = false;
        const updates = new Map<string, Point>();
        motion.forEach((state, id) => {
            state.vx = clampSpeed(state.vx);
            state.vy = clampSpeed(state.vy);
            if (state.vx !== 0 || state.vy !== 0) {
                changed = true;
                state.x += state.vx;
                state.y += state.vy;
            }
            state.vx *= DAMPING;
            state.vy *= DAMPING;
            if (Math.abs(state.vx) < REST_SPEED) state.vx = 0;
            if (Math.abs(state.vy) < REST_SPEED) state.vy = 0;
            if (state.vx !== 0 || state.vy !== 0) moving = true;
            updates.set(id, { x: state.x, y: state.y });
        });

        if (changed) {
            setNodes((current) => current.map((node) => {
                const next = updates.get(node.id);
                return next ? { ...node, position: { x: next.x, y: next.y } } : node;
            }));
        }

        // Settle: only once the pointer has let go, so handle sides never change mid-drag.
        if (!dragging && (framesRun >= MAX_SETTLE_FRAMES || (!overlapping && !moving))) {
            const positions = new Map<string, Point>();
            for (const body of bodies) {
                positions.set(body.id, updates.get(body.id) ?? { x: body.x, y: body.y });
            }
            pinned.clear();
            motion.clear();
            onSettled(positions);
            return;
        }

        if (overlapping || moving) {
            schedule();
        }
    }

    return {
        dragStart(nodes) {
            dragging = true;
            reduceMotion = typeof window !== "undefined"
                && window.matchMedia(REDUCED_MOTION_QUERY).matches;
            pinNodes(nodes);
            start();
        },
        drag(nodes) {
            pinNodes(nodes);
            start();
        },
        dragStop(nodes) {
            pinNodes(nodes);
            dragging = false;
            start();
        },
        settleSoon() {
            start();
        },
        reset() {
            if (frameId !== null) window.cancelAnimationFrame(frameId);
            frameId = null;
            pinned.clear();
            motion.clear();
            dragging = false;
        },
        dispose() {
            if (frameId !== null) window.cancelAnimationFrame(frameId);
            frameId = null;
        },
    };
}

export function useNodeDragPhysics<T extends Node>(
    options: NodeDragPhysicsOptions<T>,
): NodeDragPhysics {
    const latest = useRef(options);
    const { resetKey } = options;
    const engine = useRef<NodeDragPhysics | null>(null);

    useEffect(() => {
        latest.current = options;
    });

    useEffect(() => {
        const instance = createDragPhysics(latest);
        engine.current = instance;
        return () => {
            instance.dispose();
            if (engine.current === instance) {
                engine.current = null;
            }
        };
    }, []);

    useEffect(() => {
        engine.current?.reset();
    }, [resetKey]);

    const dragStart = useCallback((nodes: Node[]) => {
        engine.current?.dragStart(nodes);
    }, []);
    const drag = useCallback((nodes: Node[]) => {
        engine.current?.drag(nodes);
    }, []);
    const dragStop = useCallback((nodes: Node[]) => {
        engine.current?.dragStop(nodes);
    }, []);
    const settleSoon = useCallback(() => {
        engine.current?.settleSoon();
    }, []);
    const reset = useCallback(() => {
        engine.current?.reset();
    }, []);
    const dispose = useCallback(() => {
        engine.current?.dispose();
    }, []);

    return useMemo(() => ({
        dragStart,
        drag,
        dragStop,
        settleSoon,
        reset,
        dispose,
    }), [dragStart, drag, dragStop, settleSoon, reset, dispose]);
}
