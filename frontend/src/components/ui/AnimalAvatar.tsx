import "./AnimalAvatar.css";

const animals = [
    { name: "cat", face: "🐱", background: "linear-gradient(145deg, #ffe073, #ff9a5c)" },
    { name: "dog", face: "🐶", background: "linear-gradient(145deg, #8ee7ff, #6ea7ff)" },
    { name: "monkey", face: "🐵", background: "linear-gradient(145deg, #d6a0ff, #fa86b8)" },
    { name: "fox", face: "🦊", background: "linear-gradient(145deg, #ffc66e, #ff805b)" },
    { name: "panda", face: "🐼", background: "linear-gradient(145deg, #a5f0d0, #57cbb0)" },
    { name: "rabbit", face: "🐰", background: "linear-gradient(145deg, #ffc6e0, #c69aff)" },
    { name: "bear", face: "🐻", background: "linear-gradient(145deg, #ffd17a, #ef9b65)" },
];

interface AnimalAvatarProps {
    identity: string;
    name: string;
    size?: "small" | "medium";
    className?: string;
    decorative?: boolean;
}

function AnimalAvatar({
    identity,
    name,
    size = "medium",
    className = "",
    decorative = false,
}: AnimalAvatarProps) {
    const seed = identity || name;
    const hash = Array.from(seed).reduce(
        (value, character) => (value * 31 + character.codePointAt(0)!) >>> 0,
        7,
    );
    const animal = animals[hash % animals.length];

    return (
        <span
            className={`animal-avatar animal-avatar--${size} ${className}`.trim()}
            style={{ background: animal.background }}
            role={decorative ? undefined : "img"}
            aria-label={decorative ? undefined : `${name}'s ${animal.name} avatar`}
            aria-hidden={decorative || undefined}
            title={decorative ? undefined : `${name} · ${animal.name}`}
        >
            <span aria-hidden="true">{animal.face}</span>
        </span>
    );
}

export default AnimalAvatar;