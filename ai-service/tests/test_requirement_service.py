import json
import os
import unittest
from types import SimpleNamespace
from unittest.mock import patch

os.environ.setdefault("GROQ_API_KEY", "test-key")

from services.groq_service import MAX_COMPLETION_TOKENS
from services.requirement_service import analyze_with_ai
from services.scope_drift_service import analyze_scope_drift


class RequirementServiceTests(unittest.TestCase):
    def test_analysis_uses_completion_budget_and_returns_required_fields(self):
        response_data = {
            "projectTitle": "Online Store",
            "projectOverview": "Build an online store.",
            "requirements": [
                {
                    "title": "Online store",
                    "description": "Build an online store.",
                    "classification": "EXPLICIT",
                    "evidence": [{"text": "online store"}],
                    "confidence": 1.0,
                }
            ],
            "ambiguities": [],
            "missingDecisions": [],
            "conflicts": [],
            "suggestedDeliverables": [],
            "suggestedRelationships": [],
        }
        response = SimpleNamespace(
            choices=[
                SimpleNamespace(
                    message=SimpleNamespace(content=json.dumps(response_data))
                )
            ]
        )

        with patch(
            "services.requirement_service.client.chat.completions.create",
            return_value=response,
        ) as create_completion:
            result = analyze_with_ai("Build an online store.")

        self.assertEqual(
            MAX_COMPLETION_TOKENS,
            create_completion.call_args.kwargs["max_completion_tokens"],
        )
        self.assertEqual(
            {
                "projectTitle",
                "projectOverview",
                "requirements",
                "ambiguities",
                "missingDecisions",
                "conflicts",
                "suggestedDeliverables",
                "suggestedRelationships",
            },
            set(result),
        )

    def test_scope_drift_uses_same_completion_budget(self):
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
            analyze_scope_drift({"requirements": []}, "Add a checkout flow.")

        self.assertEqual(
            MAX_COMPLETION_TOKENS,
            create_completion.call_args.kwargs["max_completion_tokens"],
        )


if __name__ == "__main__":
    unittest.main()
