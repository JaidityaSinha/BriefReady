export const animalAvatarCount = 19;

function identityHash(identity: string) {
    return Array.from(identity).reduce(
        (value, character) => (value * 31 + character.codePointAt(0)!) >>> 0,
        7,
    );
}

export function getStableAnimalAvatarIndex(identity: string, count = animalAvatarCount) {
    return identityHash(identity) % count;
}

export function getAnimalAvatarAssignments(identities: string[]) {
    const assignments = new Map<string, number>();
    const usedIndexes = new Set<number>();
    [...new Set(identities)].sort().forEach((identity) => {
        const preferredIndex = getStableAnimalAvatarIndex(identity);
        let index = preferredIndex;
        while (usedIndexes.has(index) && usedIndexes.size < animalAvatarCount) {
            index = (index + 1) % animalAvatarCount;
        }
        assignments.set(identity, index);
        usedIndexes.add(index);
    });
    return assignments;
}