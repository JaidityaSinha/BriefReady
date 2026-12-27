import os
import unittest

os.environ.setdefault("GROQ_API_KEY", "test-key")

from benchmarks.run_scope_drift_benchmark import _metrics


class ScopeDriftBenchmarkTests(unittest.TestCase):
    def test_reports_class_metrics_false_removal_and_calibrated_threshold(self):
        cases = [
            {"expectedType": "NEEDS_CLARIFICATION", "expectedRequirementIds": ["r1"]},
            {"expectedType": "REMOVED", "expectedRequirementIds": ["r2"]},
            {"expectedType": "MODIFIED", "expectedRequirementIds": ["r3"]},
        ]
        predictions = [
            {"changeType": "MODIFIED", "affectedRequirementIds": ["r1"], "confidence": 0.31},
            {"changeType": "REMOVED", "affectedRequirementIds": ["r2"], "confidence": 0.9},
            {"changeType": "REMOVED", "affectedRequirementIds": ["r3"], "confidence": 0.8},
        ]

        metrics = _metrics(cases, predictions)

        self.assertAlmostEqual(1 / 3, metrics["accuracy"])
        self.assertEqual(1 / 2, metrics["falseRemovalRate"])
        self.assertEqual(0.8, metrics["calibratedClarificationThreshold"])
        self.assertIn("precision", metrics["perClass"]["REMOVED"])
        self.assertIsNotNone(metrics["confidenceExpectedCalibrationError10Bins"])


if __name__ == "__main__":
    unittest.main()
