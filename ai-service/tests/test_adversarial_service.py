import json
import os
import unittest
from types import SimpleNamespace
from unittest.mock import patch
from fastapi import HTTPException

os.environ.setdefault("GROQ_API_KEY", "test-key")

from api.adversarial import AdversarialBriefRequest, analyze_adversarial
from services.adversarial_service import (
    InvalidAdversarialResponseError,
    analyze_adversarial_brief,
    correlate_adversarial_findings,
)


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
            "affectedRequirementIds": ["R1"],
            "evidence": ["Use a payment provider."],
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

    def test_successful_empty_findings_are_preserved(self):
        response = SimpleNamespace(choices=[SimpleNamespace(message=SimpleNamespace(content='{"findings":[]}'))])
        with patch("services.adversarial_service.client.chat.completions.create", return_value=response):
            result = analyze_adversarial_brief({"projectOverview": "Checkout", "requirements": []}, "SECURITY")
        self.assertEqual([], result["findings"])

    def test_rejects_malformed_finding_instead_of_returning_empty_success(self):
        response = SimpleNamespace(choices=[SimpleNamespace(message=SimpleNamespace(
            content='{"findings":[{"analyst":"SECURITY"}]}'
        ))])
        with patch("services.adversarial_service.client.chat.completions.create", return_value=response):
            with self.assertRaises(InvalidAdversarialResponseError):
                analyze_adversarial_brief({"projectOverview": "Checkout", "requirements": []}, "SECURITY")

    def test_api_reports_malformed_model_output_as_upstream_failure(self):
        with patch("api.adversarial.analyze_adversarial_brief",
                   side_effect=InvalidAdversarialResponseError("malformed response")):
            with self.assertRaises(HTTPException) as error:
                analyze_adversarial(AdversarialBriefRequest(
                    brief={"projectOverview": "Checkout", "requirements": []},
                    analyst="SECURITY",
                ))
        self.assertEqual(502, error.exception.status_code)
        self.assertEqual("INVALID_AI_RESPONSE", error.exception.detail["error"])

    def test_analyst_receives_every_requirement_and_reasoning_guidance(self):
        requirements = [{"id": f"R{index}", "title": f"Requirement {index}", "description": f"Detail {index}"}
                        for index in range(45)]
        response = SimpleNamespace(choices=[SimpleNamespace(message=SimpleNamespace(content='{"findings":[]}'))])
        with patch("services.adversarial_service.client.chat.completions.create", return_value=response) as create:
            analyze_adversarial_brief({"projectOverview": "Checkout", "requirements": requirements}, "SECURITY")
        prompt = create.call_args.kwargs["messages"][0]["content"]
        self.assertIn('"id":"R44"', prompt)
        self.assertIn("systematically assess every requirement", prompt)
        self.assertEqual("medium", create.call_args.kwargs["reasoning_effort"])

    def test_analyst_receives_current_context_without_duplicate_version_snapshots(self):
        requirements = [{"id": f"R{index}", "title": f"Requirement {index}"}
                        for index in range(45)]
        saved_snapshot = {
            "projectId": "project-1",
            "versionNumber": 3,
            "projectName": "Checkout",
            "originalRequest": "Build a checkout flow.",
            "projectOverview": "A checkout system.",
            "requirements": [{"id": "archived-requirement"}],
            "conflicts": ["Archived conflict"],
            "suggestedDeliverables": [{"title": "Checkout flow"}],
        }
        brief = {
            "project": {"id": "project-1", "name": "Checkout", "originalRequest": "Build a checkout flow."},
            "projectOverview": json.dumps(saved_snapshot),
            "requirements": requirements,
            "evidence": [{"sourceText": "Current evidence."}],
            "clarifications": [{"question": "Current question?", "answer": "Current answer."}],
            "decisions": [{"decisionText": "Current decision."}],
            "scopeChanges": [{"description": "Current change."}],
            "relationships": [{"reason": "Current dependency."}],
            "briefVersion": {"versionLabel": "v3.0.0", "snapshot": json.dumps(saved_snapshot)},
            "briefHistory": [{"snapshot": json.dumps(saved_snapshot)}] * 100,
        }
        response = SimpleNamespace(choices=[SimpleNamespace(message=SimpleNamespace(content='{"findings":[]}'))])

        with patch("services.adversarial_service.client.chat.completions.create", return_value=response) as create:
            analyze_adversarial_brief(brief, "SECURITY")

        prompt = create.call_args.kwargs["messages"][0]["content"]
        context = json.loads(prompt.split("PROJECT CONTEXT: ", 1)[1])
        self.assertEqual(requirements, context["requirements"])
        self.assertEqual("A checkout system.", context["projectOverview"]["projectOverview"])
        self.assertNotIn("requirements", context["projectOverview"])
        self.assertEqual(brief["evidence"], context["evidence"])
        self.assertEqual(brief["clarifications"], context["clarifications"])
        self.assertEqual(brief["decisions"], context["decisions"])
        self.assertEqual(brief["scopeChanges"], context["scopeChanges"])
        self.assertEqual(brief["relationships"], context["relationships"])
        self.assertNotIn("briefHistory", context)
        self.assertNotIn("snapshot", context.get("briefVersion", {}))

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
