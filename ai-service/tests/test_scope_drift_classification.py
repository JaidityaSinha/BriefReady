import json
import os
import unittest
from types import SimpleNamespace
from unittest.mock import patch

os.environ.setdefault("GROQ_API_KEY", "test-key")

from services.scope_drift_service import analyze_scope_drift


class ScopeDriftClassificationTests(unittest.TestCase):
    def test_prompt_defines_and_examples_each_requested_classification(self):
        response = SimpleNamespace(
            choices=[
                SimpleNamespace(
                    message=SimpleNamespace(content='{"changes": []}')
                )
            ]
        )

        with patch(
            "services.scope_drift_service.client.chat.completions.create",
            return_value=response,
        ) as create_completion:
            analyze_scope_drift(
                {"requirements": [{"id": "R1", "title": "Create a website"}]},
                "Add product comparison and an admin inventory export.",
            )

        prompt = create_completion.call_args.kwargs["messages"][0]["content"]
        for expected_text in (
            "NEW: Use when the request adds genuinely new functionality",
            "MODIFIED: Use only when an existing requirement is extended",
            "CONFLICTING: Use when the request explicitly reverses, prohibits,",
            "adds product comparison functionality",
            "adds Stripe alongside both methods: MODIFIED",
            "remove Razorpay and",
            "checkout without authentication: CONFLICTING",
            "unrelated admin inventory export",
            "Match each change to the most specific relevant approved requirement",
            "explain exactly how the new",
            "request opposes it.",
        ):
            with self.subTest(expected_text=expected_text):
                self.assertIn(expected_text, prompt)

    def test_conflicting_classification_survives_postprocessing(self):
        approved_brief = {
            "requirements": [
                {"id": "R-payment", "title": "Razorpay and cash on delivery"}
            ]
        }
        new_request = "Remove Razorpay and support cash on delivery only."
        response_data = {
            "changes": [
                {
                    "tempId": "model-temp",
                    "title": "Remove Razorpay",
                    "changeType": "CONFLICTING",
                    "description": "Use cash on delivery only.",
                    "affectedRequirementIds": ["R-payment"],
                    "impact": "MEDIUM",
                    "reason": (
                        "This removes Razorpay, which is explicitly approved."
                    ),
                    "evidence": [{"text": new_request}],
                }
            ]
        }
        response = SimpleNamespace(
            choices=[
                SimpleNamespace(
                    message=SimpleNamespace(
                        content=json.dumps(response_data)
                    )
                )
            ]
        )

        with patch(
            "services.scope_drift_service.client.chat.completions.create",
            return_value=response,
        ):
            result = analyze_scope_drift(approved_brief, new_request)

        change = result["changes"][0]
        self.assertEqual("CONFLICTING", change["changeType"])
        self.assertEqual(["R-payment"], change["affectedRequirementIds"])
        self.assertIn("explicitly approved", change["reason"])


if __name__ == "__main__":
    unittest.main()
