import "./AnimalAvatar.css";
import { getStableAnimalAvatarIndex } from "./animalAvatarAssignments";

const animals = [
    { name: "cat", image: "/001-cat.png" },
    { name: "panda", image: "/002-panda.png" },
    { name: "rabbit", image: "/003-rabbit.png" },
    { name: "meerkat", image: "/004-meerkat.png" },
    { name: "bear", image: "/005-bear.png" },
    { name: "chicken", image: "/006-chicken.png" },
    { name: "duck", image: "/007-duck.png" },
    { name: "dog", image: "/008-dog.png" },
    { name: "penguin", image: "/009-penguin.png" },
    { name: "gorilla", image: "/010-gorilla.png" },
    { name: "sloth", image: "/011-sloth.png" },
    { name: "giraffe", image: "/012-giraffe.png" },
    { name: "dog", image: "/013-dog-1.png" },
    { name: "lion", image: "/014-lion.png" },
    { name: "fox", image: "/015-fox.png" },
    { name: "puffer fish", image: "/016-puffer-fish.png" },
    { name: "shark", image: "/017-shark.png" },
    { name: "bear", image: "/018-bear-1.png" },
    { name: "koala", image: "/019-koala.png" },
];

interface AnimalAvatarProps {
    identity: string;
    name: string;
    animalIndex?: number;
    size?: "small" | "medium";
    className?: string;
    decorative?: boolean;
}

function AnimalAvatar({
    identity,
    name,
    animalIndex,
    size = "medium",
    className = "",
    decorative = false,
}: AnimalAvatarProps) {
    const seed = identity || name;
    const index = animalIndex == null
        ? getStableAnimalAvatarIndex(seed)
        : ((animalIndex % animals.length) + animals.length) % animals.length;
    const animal = animals[index];

    return (
        <span
            className={`animal-avatar animal-avatar--${size} ${className}`.trim()}
            role={decorative ? undefined : "img"}
            aria-label={decorative ? undefined : `${name}'s ${animal.name} avatar`}
            aria-hidden={decorative || undefined}
            title={decorative ? undefined : `${name} · ${animal.name}`}
        >
            <img src={animal.image} alt="" draggable={false} />
        </span>
    );
}

export default AnimalAvatar;