import os
import re
from functools import lru_cache

UUID_PATTERN = re.compile(
    r"\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-"
    r"[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\b"
)


@lru_cache(maxsize=1)
def _embedding_model():
    from fastembed import TextEmbedding

    model_name = os.getenv(
        "SCOPE_DRIFT_EMBEDDING_MODEL", "BAAI/bge-small-en-v1.5"
    )
    return TextEmbedding(model_name=model_name)


def _normalized_text(value):
    return " ".join(str(value or "").split())


def _requirement_text(requirement):
    return _normalized_text(
        f"{requirement.get('title', '')}. {requirement.get('description', '')}"
    )


def retrieve_requirement_candidates(changes, requirements, limit=None, model=None):
    """Return semantic top-k candidates per incoming change plus exact ID matches."""
    if not changes or not requirements:
        return [[] for _ in changes]

    if limit is None:
        limit = int(os.getenv("SCOPE_DRIFT_CANDIDATE_LIMIT", "5"))
    if limit < 1:
        raise ValueError("SCOPE_DRIFT_CANDIDATE_LIMIT must be greater than zero")

    model = model or _embedding_model()
    requirement_texts = [_requirement_text(item) for item in requirements]
    change_texts = [
        _normalized_text(
            f"{change.get('title', '')}. {change.get('description', '')}. "
            + " ".join(evidence.get("text", "") for evidence in change.get("evidence", []))
        )
        for change in changes
    ]
    raw_vectors = [list(map(float, row)) for row in model.embed(change_texts + requirement_texts)]

    def unit_vector(vector):
        norm = sum(value * value for value in vector) ** 0.5
        return [value / norm for value in vector] if norm else vector

    vectors = [unit_vector(vector) for vector in raw_vectors]
    incoming_vectors = vectors[: len(changes)]
    requirement_vectors = vectors[len(changes) :]

    id_to_requirement = {
        str(requirement.get("id")).lower(): requirement for requirement in requirements
    }
    results = []
    for change, vector in zip(changes, incoming_vectors):
        similarities = [sum(a * b for a, b in zip(item, vector)) for item in requirement_vectors]
        ranked_indices = sorted(
            range(len(similarities)), key=lambda index: similarities[index], reverse=True
        )[: min(limit, len(requirements))]
        candidates = [requirements[int(index)] for index in ranked_indices]
        exact_ids = {item.lower() for item in
            UUID_PATTERN.findall(
                " ".join(
                    [change.get("title", ""), change.get("description", "")]
                    + [item.get("text", "") for item in change.get("evidence", [])]
                )
            )
        }
        exact_candidates = [id_to_requirement[item] for item in sorted(exact_ids) if item in id_to_requirement]
        candidates = exact_candidates + [
            item for item in candidates if str(item.get("id")).lower() not in exact_ids
        ]
        # Keep explicit identity matches even if this makes the candidate set exceed top-k.
        results.append(candidates)
    return results
