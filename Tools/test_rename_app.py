import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import rename_app as r


class RenameTest(unittest.TestCase):
    def test_small_words_follow_the_name(self):
        self.assertEqual(r.rename("Not a NOOP file. A NOOP one", "en"), "Not an Opmax file. An Opmax one")
        self.assertEqual(r.rename("Ce que NOOP lit, les scores de NOOP", "fr"), r"Ce qu\'Opmax lit, les scores d\'Opmax")
        self.assertEqual(r.rename("NOOPs Schlüssel", "de"), r"Opmax\' Schlüssel")
        self.assertEqual(r.rename("a NOOP", "es"), "a Opmax")

    def test_works_against_chinese_text(self):
        self.assertEqual(r.rename("因此NOOP会", "zh"), "因此Opmax会")

    def test_kotlin_changes_text_and_nothing_else(self):
        code = 'val a = Palette.NOOP // NOOP reads\n/* "NOOP" */ log("NOOP\'s \\"NOOP\\" $NOOP_X")\nval q = \'"\'; f("""\n  NOOP""")'
        want = 'val a = Palette.NOOP // NOOP reads\n/* "NOOP" */ log("Opmax\'s \\"Opmax\\" $NOOP_X")\nval q = \'"\'; f("""\n  Opmax""")'
        self.assertEqual(r.rename_kotlin(code), want)

    def test_noops_own_history_and_credit_stay(self):
        line = '<string name="l10n_app_changelog_x">NOOP</string>'
        self.assertEqual(r.rename_xml(line, "en"), line)
        for keep in r.KEEP_TEXT:
            self.assertEqual(r.rename(keep, "en"), keep)

    def test_nothing_is_left_in_the_app(self):
        sys.argv = ["rename_app.py", "--check"]
        self.assertEqual(r.main(), 0)


if __name__ == "__main__":
    unittest.main()
