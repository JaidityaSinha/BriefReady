import unittest

from services.scope_drift_matching import retrieve_requirement_candidates


class FakeEmbeddingModel:
    def __init__(self, vectors):
        self.vectors = vectors
        self.documents = None

    def embed(self, documents):
        self.documents = list(documents)
        return self.vectors


class ScopeDriftMatchingTests(unittest.TestCase):
    def test_returns_semantic_top_k_candidates_in_similarity_order(self):
        requirements = [
            {"id": "r-pay", "title": "Payment processing", "description": "Checkout gateway"},
            {"id": "r-auth", "title": "Authentication", "description": "Sign-in"},
            {"id": "r-ship", "title": "Shipping", "description": "Delivery"},
        ]
        model = FakeEmbeddingModel([
            [1.0, 0.0],  # Incoming payment request
            [0.9, 0.1],  # Payment requirement
            [0.8, 0.2],  # Authentication requirement
            [0.0, 1.0],  # Shipping requirement
        ])

        candidates = retrieve_requirement_candidates(
            [{"title": "Change checkout gateway", "description": "Use Stripe"}],
            requirements,
            limit=2,
            model=model,
        )

        self.assertEqual(["r-pay", "r-auth"], [item["id"] for item in candidates[0]])
        self.assertEqual(4, len(model.documents))

    def test_explicit_requirement_id_is_retained_outside_top_k(self):
        requirement_id = "12345678-1234-1234-1234-123456789abc"
        requirements = [
            {"id": requirement_id, "title": "Billing", "description": "Invoices"},
            {"id": "other", "title": "Unrelated", "description": "Records"},
        ]
        model = FakeEmbeddingModel([
            [1.0, 0.0],
            [0.0, 1.0],
            [0.9, 0.1],
        ])
        changes = [{"title": "Requirement", "description": "Adjust behavior", "evidence": [{"text": f"Please update {requirement_id}."}]}]

        candidates = retrieve_requirement_candidates(changes, requirements, limit=1, model=model)

        self.assertEqual(requirement_id, candidates[0][0]["id"])


if __name__ == "__main__":
    unittest.main()
