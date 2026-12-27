import json
import os
import unittest
from types import SimpleNamespace
from unittest.mock import patch

os.environ.setdefault("GROQ_API_KEY", "test-key")

from services.scope_drift_service import analyze_scope_drift


class ScopeDriftClassificationTests(unittest.TestCase):
    def test_extracts_then_retrieves_candidates_then_classifies(self):
        approved_brief = {
            "requirements": [
                {"id": "R-payment", "title": "Payment processing", "description": "Use Razorpay for checkout."}
            ]
        }
        new_request = "Replace Razorpay with Stripe for checkout."
        extraction_response = {
            "changes": [
                {
                    "title": "Use Stripe for checkout",
                    "description": "Replace the current Razorpay checkout with Stripe.",
                    "evidence": [{"text": "Replace Razorpay with Stripe for checkout."}],
                }
            ]
        }
        classification_response = {
            "changes": [
                {
                    "tempId": "SD1",
                    "title": "Wrong model title is replaced by extraction",
                    "changeType": "CONFLICTING",
                    "confidence": 0.91,
                    "description": "Wrong model text is replaced by extraction.",
                    "affectedRequirementIds": ["R-payment"],
                    "impact": "MEDIUM",
                    "reason": "The provider is being replaced.",
                    "evidence": [{"text": "hallucinated quote"}],
                }
            ]
        }
        responses = [extraction_response, classification_response]
        completion_results = [
            SimpleNamespace(choices=[SimpleNamespace(message=SimpleNamespace(content=json.dumps(value)))])
            for value in responses
        ]
        with patch(
            "services.scope_drift_service.client.chat.completions.create",
            side_effect=completion_results,
        ) as complete, patch(
            "services.scope_drift_service.retrieve_requirement_candidates",
            return_value=[[approved_brief["requirements"][0]]],
        ) as retrieve:
            result = analyze_scope_drift(approved_brief, new_request)

        change = result["changes"][0]
        self.assertEqual("CONFLICTING", change["changeType"])
        self.assertEqual(["R-payment"], change["affectedRequirementIds"])
        self.assertEqual("Use Stripe for checkout", change["title"])
        self.assertEqual(new_request, change["evidence"][0]["text"])
        self.assertEqual(2, complete.call_count)
        retrieve.assert_called_once()
        self.assertIn("clear replacement is MODIFIED", complete.call_args.kwargs["messages"][0]["content"])

    def test_empty_extraction_skips_embedding_and_classification(self):
        empty = SimpleNamespace(choices=[SimpleNamespace(message=SimpleNamespace(content='{"changes": []}'))])
        with patch("services.scope_drift_service.client.chat.completions.create", return_value=empty) as complete, \
                patch("services.scope_drift_service.retrieve_requirement_candidates") as retrieve:
            result = analyze_scope_drift({"requirements": []}, "Nothing changed.")
        self.assertEqual([], result["changes"])
        complete.assert_called_once()
        retrieve.assert_not_called()

    def test_invalid_non_candidate_match_is_rejected(self):
        approved = {"id": "R-allowed", "title": "Payment", "description": "Checkout"}
        extracted = {"changes": [{"title": "Export", "description": "Export reports.", "evidence": [{"text": "Export reports."}]}]}
        classified = {"changes": [{"tempId": "SD1", "title": "Export", "changeType": "MODIFIED", "confidence": 0.7, "description": "Export reports.", "affectedRequirementIds": ["invented"], "impact": "LOW", "reason": "Model output id is not a candidate.", "evidence": [{"text": "Export reports."}]}]}
        responses = [extracted, classified]
        completion_results = [SimpleNamespace(choices=[SimpleNamespace(message=SimpleNamespace(content=json.dumps(value)))]) for value in responses]
        with patch("services.scope_drift_service.client.chat.completions.create", side_effect=completion_results), \
                patch("services.scope_drift_service.retrieve_requirement_candidates", return_value=[[approved]]):
            with self.assertRaisesRegex(ValueError, "outside its candidate set"):
                analyze_scope_drift({"requirements": [approved]}, "Export reports.")


if __name__ == "__main__":
    unittest.main()
