import argparse
import json
from pathlib import Path

from models.analysis_schema import ScopeDriftResponse
from services.groq_service import MAX_COMPLETION_TOKENS, MODEL_NAME, client
from services.scope_drift_service import analyze_scope_drift


DATASET = Path(__file__).with_name("scope_drift_v1.json")
CLASSES = ("NEW", "MODIFIED", "REMOVED", "CONFLICTING", "NEEDS_CLARIFICATION")


def _legacy_prediction(case):
    prompt = f"""
Compare this new client request to its approved brief and classify changes.
Use NEW for unrelated new functionality. Use MODIFIED only for compatible
refinements. Prefer CONFLICTING when the request removes, reverses, or
contradicts approved behavior, including clear replacements. Use REMOVED for
an explicitly withdrawn capability. Do not assume removal from omission.
Return matching approved requirement IDs, exact evidence quotes, impact, and
reason. This prompt captures the previous one-pass classifier behavior.

APPROVED BRIEF: {json.dumps({"requirements": case["baseline"]})}
NEW REQUEST: {case["request"]}
"""
    response = client.chat.completions.create(
        model=MODEL_NAME,
        messages=[{"role": "user", "content": prompt}],
        temperature=0,
        max_completion_tokens=MAX_COMPLETION_TOKENS,
        response_format={
            "type": "json_schema",
            "json_schema": {
                "name": "legacy_scope_drift_benchmark",
                "strict": True,
                "schema": {
                    "type": "object",
                    "additionalProperties": False,
                    "properties": {"changes": {
                        "type": "array",
                        "items": {
                            "type": "object",
                            "additionalProperties": False,
                            "properties": {
                                "tempId": {"type": "string"},
                                "title": {"type": "string"},
                                "changeType": {"type": "string", "enum": ["NEW", "MODIFIED", "CONFLICTING", "REMOVED"]},
                                "description": {"type": "string"},
                                "affectedRequirementIds": {"type": "array", "items": {"type": "string"}},
                                "impact": {"type": "string", "enum": ["LOW", "MEDIUM", "HIGH"]},
                                "reason": {"type": "string"},
                                "evidence": {"type": "array", "items": {"type": "object", "additionalProperties": False, "properties": {"text": {"type": "string"}}, "required": ["text"]}},
                            },
                            "required": ["tempId", "title", "changeType", "description", "affectedRequirementIds", "impact", "reason", "evidence"],
                        },
                    }},
                    "required": ["changes"],
                },
            },
        },
    )
    data = json.loads(response.choices[0].message.content)
    return data["changes"][0] if data.get("changes") else None


def _current_prediction(case):
    result = analyze_scope_drift(
        {"requirements": case["baseline"]}, case["request"]
    )
    return result["changes"][0] if result.get("changes") else None


def _f1(tp, fp, fn):
    precision = tp / (tp + fp) if tp + fp else 0.0
    recall = tp / (tp + fn) if tp + fn else 0.0
    return 2 * precision * recall / (precision + recall) if precision + recall else 0.0


def _metrics(cases, predictions):
    expected = [case["expectedType"] for case in cases]
    actual = [prediction.get("changeType") if prediction else "NONE" for prediction in predictions]
    accuracy = sum(want == got for want, got in zip(expected, actual)) / len(cases)
    per_class = {}
    for label in (*CLASSES, "NONE"):
        tp = sum(want == label and got == label for want, got in zip(expected, actual))
        fp = sum(want != label and got == label for want, got in zip(expected, actual))
        fn = sum(want == label and got != label for want, got in zip(expected, actual))
        per_class[label] = {"precision": tp / (tp + fp) if tp + fp else 0.0,
                            "recall": tp / (tp + fn) if tp + fn else 0.0}
    expected_removals = sum(label == "REMOVED" for label in expected)
    false_removals = sum(got == "REMOVED" and want != "REMOVED" for want, got in zip(expected, actual))
    negatives = len(cases) - expected_removals
    match_cases = [(case, prediction) for case, prediction in zip(cases, predictions)
                   if case["expectedRequirementIds"]]
    matching_accuracy = (
        sum(set(case["expectedRequirementIds"]) == set(prediction.get("affectedRequirementIds", []))
            for case, prediction in match_cases if prediction is not None)
        / len(match_cases)
    ) if match_cases else 1.0
    clarified = sum(label == "NEEDS_CLARIFICATION" for label in actual)
    confident = [(prediction.get("confidence"), want == got)
                 for want, got, prediction in zip(expected, actual, predictions)
                 if prediction is not None and prediction.get("confidence") is not None]
    ece = 0.0
    if confident:
        for index in range(10):
            bucket = [(score, correct) for score, correct in confident
                      if index / 10 <= score < (index + 1) / 10
                      or index == 9 and score == 1.0]
            if bucket:
                ece += len(bucket) / len(confident) * abs(
                    sum(score for score, _ in bucket) / len(bucket)
                    - sum(correct for _, correct in bucket) / len(bucket)
                )
    threshold_candidates = sorted({0.0, 1.0, *(score for score, _ in confident)})
    calibrated = None
    if any(label == "NEEDS_CLARIFICATION" for label in expected) and confident:
        options = []
        for threshold in threshold_candidates:
            thresholded = [
                "NEEDS_CLARIFICATION" if prediction is not None
                and prediction.get("confidence", 1.0) < threshold
                else actual[index]
                for index, prediction in enumerate(predictions)
            ]
            tp = sum(want == "NEEDS_CLARIFICATION" and got == "NEEDS_CLARIFICATION"
                     for want, got in zip(expected, thresholded))
            fp = sum(want != "NEEDS_CLARIFICATION" and got == "NEEDS_CLARIFICATION"
                     for want, got in zip(expected, thresholded))
            fn = sum(want == "NEEDS_CLARIFICATION" and got != "NEEDS_CLARIFICATION"
                     for want, got in zip(expected, thresholded))
            options.append((_f1(tp, fp, fn), -threshold, threshold))
        calibrated = max(options)[2]
    return {
        "accuracy": accuracy,
        "perClass": per_class,
        "requirementMatchingAccuracy": matching_accuracy,
        "falseRemovalRate": false_removals / negatives if negatives else 0.0,
        "humanClarificationRate": clarified / len(cases),
        "confidenceExpectedCalibrationError10Bins": ece if confident else None,
        "calibratedClarificationThreshold": calibrated,
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--dataset", type=Path, default=DATASET)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    cases = json.loads(args.dataset.read_text(encoding="utf-8"))
    legacy = [_legacy_prediction(case) for case in cases]
    current = [_current_prediction(case) for case in cases]
    report = {
        "dataset": str(args.dataset),
        "cases": len(cases),
        "legacy": _metrics(cases, legacy),
        "improved": _metrics(cases, current),
        "predictions": [
            {"id": case["id"], "expected": case["expectedType"],
             "legacy": old, "improved": new}
            for case, old, new in zip(cases, legacy, current)
        ],
    }
    rendered = json.dumps(report, indent=2)
    if args.output:
        args.output.write_text(rendered + "\n", encoding="utf-8")
    print(rendered)


if __name__ == "__main__":
    main()
