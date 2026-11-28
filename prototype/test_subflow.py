import tempfile
import unittest
from pathlib import Path

import subflow
from subflow import Cue, Word, build_cues, display_width, format_timestamp, wrap_text, write_srt


class CueTests(unittest.TestCase):
    def test_basic_cue(self):
        words = [
            Word("你好", 0.0, 0.3), Word("，", 0.3, 0.35),
            Word("世界", 0.4, 0.8), Word("。", 0.8, 0.85),
        ]
        cues = build_cues(words, max_width=36, max_dur=7.0)
        self.assertGreaterEqual(len(cues), 1)
        self.assertIn("你好", cues[0].text)
        self.assertAlmostEqual(cues[0].start, 0.0, places=2)
        self.assertGreaterEqual(cues[-1].end, 0.85)

    def test_long_sentence_is_split_and_no_overlap(self):
        words = []
        t = 0.0
        for i in range(40):
            words.append(Word("字幕", t, t + 0.18))
            t += 0.2
        cues = build_cues(words, max_width=24, max_dur=3.0, min_dur=0.8)
        self.assertGreater(len(cues), 1)
        for i, c in enumerate(cues):
            self.assertLessEqual(c.duration, 3.6)
            if i + 1 < len(cues):
                self.assertLessEqual(c.end, cues[i + 1].start + 1e-6)
        self.assertLessEqual(max(display_width(c.text) for c in cues), 26)

    def test_short_gap_does_not_overlap_after_padding(self):
        words = [Word("一", 0.0, 0.2), Word("二", 0.3, 0.5), Word("三", 0.6, 0.8)]
        cues = build_cues(words, max_width=36, min_dur=1.0)
        for a, b in zip(cues, cues[1:]):
            self.assertLessEqual(a.end, b.start + 1e-6)

    def test_wrap_text(self):
        text = "这是一个很长的中文字幕测试句子用来检查换行是否正常"
        wrapped = wrap_text(text, 18)
        self.assertGreaterEqual(len(wrapped.split("\n")), 2)
        for line in wrapped.split("\n"):
            self.assertLessEqual(display_width(line), 18)

    def test_srt_format_and_utf8(self):
        cue = Cue(1.234, 3.456, "测试", "测试译文", 1)
        with tempfile.TemporaryDirectory() as d:
            path = Path(d) / "a.srt"
            write_srt([cue], path, "translated")
            content = path.read_text(encoding="utf-8")
        self.assertIn("00:00:01,234 --> 00:00:03,456", content)
        self.assertIn("测试译文", content)
        self.assertTrue(content.startswith("1\n"))

    def test_timestamp_rounding(self):
        self.assertEqual(format_timestamp(59.9999), "00:01:00,000")
        self.assertEqual(format_timestamp(3600.5), "01:00:00,500")

    def test_clean_text(self):
        self.assertEqual(subflow.clean_text("你 好 世界"), "你好世界")
        self.assertEqual(subflow.clean_text("Hello   world ."), "Hello world.")


if __name__ == "__main__":
    unittest.main()
