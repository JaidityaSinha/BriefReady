import json
import os
import unittest
from types import SimpleNamespace
from unittest.mock import patch

os.environ.setdefault("GROQ_API_KEY", "test-key")

from services.adversarial_service import analyze_adversarial_brief, correlate_adversarial_findings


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

    def test_single_analyst_call_filters_other_perspectives(self):
        brief = {"projectOverview": "Checkout", "requirements": []}
        finding = {"analyst": "SECURITY", "title": "Access", "failureScenario": "Users may see another account.",
            "affectedRequirementIds": [], "evidence": [], "severity": "HIGH", "likelihood": "LOW",
            "confidence": 0.7, "riskBasis": "CONDITIONAL", "assumptions": [], "openQuestions": [],
            "suggestedMitigation": "Enforce access checks."}
        response = SimpleNamespace(choices=[SimpleNamespace(message=SimpleNamespace(content=json.dumps({"findings": [finding]})))])
        with patch("services.adversarial_service.client.chat.completions.create", return_value=response) as create:
            result = analyze_adversarial_brief(brief, analyst="SECURITY")
        self.assertEqual(["SECURITY"], [item["analyst"] for item in result["findings"]])
        self.assertIn("requested perspective only", create.call_args.kwargs["messages"][0]["content"])

    def test_semantic_candidates_are_classified_by_llm(self):
        findings = [
            {"id": "f1", "title": "Payment retry", "failureScenario": "Payment retry may charge twice.", "affectedRequirementIds": ["r1"]},
            {"id": "f2", "title": "Duplicate billing", "failureScenario": "Retrying checkout can create duplicate charges.", "affectedRequirementIds": ["r1"]},
        ]
        response = SimpleNamespace(choices=[SimpleNamespace(message=SimpleNamespace(content=json.dumps({"relationships": [
            {"leftId": "f1", "rightId": "f2", "type": "DUPLICATE", "reason": "Same retry charge risk."}
        ]})))])
        model = SimpleNamespace(embed=lambda texts: [[1.0, 0.0], [0.99, 0.01]])
        with patch("services.scope_drift_matching._embedding_model", return_value=model), \
             patch("services.adversarial_service.client.chat.completions.create", return_value=response):
            result = correlate_adversarial_findings(findings)
        self.assertEqual("DUPLICATE", result["relationships"][0]["type"])


if __name__ == "__main__":
    unittest.main()
