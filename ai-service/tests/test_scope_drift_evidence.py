import unittest

from services.evidence_utils import add_scope_change_evidence_offsets


class ScopeDriftEvidenceTests(unittest.TestCase):
    def test_derives_code_point_offsets_from_exact_request(self):
        request = "😀 We need Stripe checkout."
        changes = [{"evidence": [{"text": "Stripe checkout"}]}]

        result = add_scope_change_evidence_offsets(changes, request)

        self.assertEqual(10, result[0]["evidence"][0]["startOffset"])
        self.assertEqual(25, result[0]["evidence"][0]["endOffset"])
        self.assertEqual(
            "Stripe checkout",
            request[
                result[0]["evidence"][0]["startOffset"]:
                result[0]["evidence"][0]["endOffset"]
            ],
        )

    def test_uses_first_occurrence_deterministically(self):
        request = "Add checkout. Then add checkout."
        changes = [{"evidence": [{"text": "add checkout"}]}]

        first = add_scope_change_evidence_offsets(changes, request)[0]
        second = add_scope_change_evidence_offsets(
            [{"evidence": [{"text": "add checkout"}]}], request
        )[0]

        self.assertEqual(
            first["evidence"][0]["startOffset"],
            second["evidence"][0]["startOffset"],
        )
        self.assertEqual(19, first["evidence"][0]["startOffset"])

    def test_rejects_nonmatching_or_empty_evidence(self):
        for evidence_text in ("", "invented quote"):
            with self.subTest(evidence_text=evidence_text):
                with self.assertRaises(ValueError):
                    add_scope_change_evidence_offsets(
                        [{"evidence": [{"text": evidence_text}]}],
                        "A different exact request.",
                    )


if __name__ == "__main__":
    unittest.main()
