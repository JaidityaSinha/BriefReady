import json
import os
import unittest
from types import SimpleNamespace
from unittest.mock import patch

os.environ.setdefault("GROQ_API_KEY", "test-key")

from services.adversarial_service import analyze_adversarial_brief


class AdversarialServiceTests(unittest.TestCase):
    def test_validates_requirement_ids_evidence_and_derives_priority(self):
        brief = {
            "projectOverview": "A store with checkout.",
            "requirements": [
                {"id": "R1", "title": "Checkout", "description": "Use a payment provider."}
            ],
        }
        finding = {
            "analyst": "SECURITY",
            "title": "Payment access",
            "failureScenario": "A user may access another user's payment details.",
            "affectedRequirementIds": ["R1", "R-unknown"],
            "evidence": ["Use a payment provider.", "fabricated quote"],
            "severity": "HIGH",
            "likelihood": "MEDIUM",
            "confidence": 0.82,
            "riskBasis": "CONDITIONAL",
            "assumptions": ["Payment records are stored."],
            "openQuestions": ["How are payment records protected?"],
            "suggestedMitigation": "Define access controls for payment data.",
        }
        response = SimpleNamespace(
            choices=[
                SimpleNamespace(
                    message=SimpleNamespace(
                        content=json.dumps({"findings": [finding]})
                    )
                )
            ]
        )

        with patch(
            "services.adversarial_service.client.chat.completions.create",
            return_value=response,
        ):
            result = analyze_adversarial_brief(brief)

        self.assertEqual(["R1"], result["findings"][0]["affectedRequirementIds"])
        self.assertEqual(["Use a payment provider."], result["findings"][0]["evidence"])
        self.assertEqual("HIGH", result["findings"][0]["priority"])
        self.assertEqual("OPEN", result["findings"][0]["status"])

    def test_rejects_empty_brief_without_calling_model(self):
        with patch(
            "services.adversarial_service.client.chat.completions.create"
        ) as create_completion:
            with self.assertRaises(ValueError):
                analyze_adversarial_brief({"requirements": [], "projectOverview": " "})
        create_completion.assert_not_called()


if __name__ == "__main__":
    unittest.main()
