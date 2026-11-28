#!/usr/bin/env python3
"""SubFlow P0: 视频 -> 词级 ASR -> 可读字幕 -> DeepSeek 翻译 -> SRT/ASS.

这是一个“先验证效果，再上 Android”的命令行原型。核心的断句/时间轴逻辑
不依赖第三方库，方便单元测试；ASR 需要 faster-whisper，音频抽取需要 ffmpeg。

示例：
  python subflow.py demo
  python subflow.py run input.mkv --outdir out --model small --translate

环境变量 DEEPSEEK_API_KEY 可代替 --api-key。
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.request
from dataclasses import asdict, dataclass
from pathlib import Path
from typing import Sequence

CJK_RE = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff\u3040-\u30ff\uac00-\ud7af]")
END_PUNCT = set("。！？!?；;…")
SOFT_PUNCT = set("，,、：:—–")
ALL_PUNCT = END_PUNCT | SOFT_PUNCT


@dataclass
class Word:
    text: str
    start: float
    end: float
    prob: float = 1.0


@dataclass
class Cue:
    start: float
    end: float
    text: str
    translation: str = ""
    id: int = 0

    @property
    def duration(self) -> float:
        return max(0.0, self.end - self.start)


def display_width(text: str) -> int:
    """CJK 全角按 2 列计，其余按 1 列。用于字幕行宽而不是字符数。"""
    width = 0
    for ch in text:
        width += 2 if CJK_RE.match(ch) else 1
    return width


def clean_text(text: str) -> str:
    text = re.sub(r"\s+", " ", text).strip()
    # 中文之间的空格去掉；中英文之间保留一个空格
    text = re.sub(r"(?<=[\u4e00-\u9fff])\s+(?=[\u4e00-\u9fff])", "", text)
    text = re.sub(r"\s+([，。！？；：、,.!?;:])", r"\1", text)
    return text


def join_words(words: Sequence[Word]) -> str:
    raw = "".join(w.text for w in words)
    return clean_text(raw)


def _sentence_groups(words: Sequence[Word], max_gap: float) -> list[list[Word]]:
    groups: list[list[Word]] = []
    cur: list[Word] = []
    for i, w in enumerate(words):
        cur.append(w)
        nxt = words[i + 1] if i + 1 < len(words) else None
        gap = (nxt.start - w.end) if nxt else 999.0
        stripped = w.text.strip()
        if (stripped and stripped[-1] in END_PUNCT) or gap >= max_gap:
            groups.append(cur)
            cur = []
    if cur:
        groups.append(cur)
    return groups


def _best_split_index(group: Sequence[Word], max_width: int) -> int | None:
    total_width = max(1, display_width(join_words(group)))
    total_dur = max(0.01, group[-1].end - group[0].start)
    best_i: int | None = None
    best_score = float("inf")
    for i in range(1, len(group)):
        left, right = group[:i], group[i:]
        lw = display_width(join_words(left))
        rw = total_width - lw
        left_dur = max(0.0, group[i - 1].end - group[0].start)
        score = abs(lw - total_width / 2) + abs(left_dur - total_dur / 2) * 2.0
        if lw > max_width:
            score += (lw - max_width) * 3
        if rw > max_width:
            score += (rw - max_width) * 3
        left_text = join_words(left)
        if left_text and left_text[-1] in ALL_PUNCT:
            score -= 10
        if group[i].start - group[i - 1].end > 0.35:
            score -= 3
        if lw < 4 or rw < 4:
            score += 8
        if score < best_score:
            best_score = score
            best_i = i
    return best_i


def _split_group(group: Sequence[Word], max_width: int, max_dur: float) -> list[list[Word]]:
    chunks: list[list[Word]] = []
    pending: list[list[Word]] = [list(group)]
    while pending:
        cur = pending.pop(0)
        text = join_words(cur)
        width = display_width(text)
        dur = cur[-1].end - cur[0].start
        if len(cur) == 1 or (width <= max_width and dur <= max_dur):
            chunks.append(cur)
            continue
        idx = _best_split_index(cur, max_width)
        if not idx:
            chunks.append(cur)
            continue
        # 两侧都要继续检查，否则左半边可能仍然超长。
        pending.insert(0, cur[idx:])
        pending.insert(0, cur[:idx])
    return chunks


def build_cues(
    words: Sequence[Word],
    max_width: int = 36,
    max_dur: float = 7.0,
    min_dur: float = 0.9,
    max_gap: float = 0.7,
    pad_start: float = 0.08,
    pad_end: float = 0.12,
) -> list[Cue]:
    """把词级时间戳变成适合阅读的字幕行。

    max_width 是“列宽”：中文 1 字=2 列，默认 36 列约等于 18 个汉字。
    """
    words = [w for w in words if w.text and w.end >= w.start]
    if not words:
        return []

    raw_cues: list[Cue] = []
    for group in _sentence_groups(words, max_gap=max_gap):
        for chunk in _split_group(group, max_width=max_width, max_dur=max_dur):
            text = join_words(chunk)
            if not text:
                continue
            raw_cues.append(Cue(start=chunk[0].start, end=chunk[-1].end, text=text))

    # 先统一算好每条的开始时间（含留白），再限制结束时间，避免互相重叠。
    for cue in raw_cues:
        cue.start = max(0.0, cue.start - pad_start)
        cue.end = max(cue.start + 0.2, cue.end + pad_end)

    for i, cue in enumerate(raw_cues):
        if i + 1 < len(raw_cues):
            limit = max(cue.start + 0.2, raw_cues[i + 1].start - 0.06)
            if cue.end > limit:
                cue.end = limit

    # 最短显示时间；必要时占用后面的静音，但不越过下一条。
    for i, cue in enumerate(raw_cues):
        if cue.duration < min_dur:
            limit = raw_cues[i + 1].start - 0.06 if i + 1 < len(raw_cues) else cue.start + min_dur
            cue.end = max(cue.end, min(cue.start + min_dur, limit))
            if i + 1 < len(raw_cues):
                cue.end = min(cue.end, max(cue.start + 0.2, limit))
        if cue.end <= cue.start:
            cue.end = cue.start + 0.2

    for i, cue in enumerate(raw_cues, 1):
        cue.id = i
    return raw_cues


def wrap_text(text: str, line_width: int = 36) -> str:
    """按显示列宽换行，优先在标点/空格处断。返回带换行符的文本。"""
    text = text.replace("\r", "").strip()
    if not text:
        return ""
    lines: list[str] = []
    for para in text.split("\n"):
        rest = para.strip()
        while rest and display_width(rest) > line_width:
            width = 0
            cut = 0
            last_soft = 0
            for i, ch in enumerate(rest):
                w = 2 if CJK_RE.match(ch) else 1
                if width + w > line_width:
                    break
                width += w
                cut = i + 1
                if ch in ALL_PUNCT or ch == " ":
                    last_soft = i + 1
            if last_soft >= max(2, int(line_width * 0.35)):
                cut = last_soft
            if cut <= 0:
                cut = 1
            lines.append(rest[:cut].rstrip())
            rest = rest[cut:].lstrip()
        if rest:
            lines.append(rest)
    return "\n".join(lines)


def format_timestamp(seconds: float, sep: str = ",") -> str:
    seconds = max(0.0, seconds)
    ms = int(round(seconds * 1000))
    h, ms = divmod(ms, 3_600_000)
    m, ms = divmod(ms, 60_000)
    s, ms = divmod(ms, 1000)
    return f"{h:02d}:{m:02d}:{s:02d}{sep}{ms:03d}"


def _cue_text(cue: Cue, mode: str, line_width: int) -> str:
    if mode == "source":
        return wrap_text(cue.text, line_width)
    if mode == "translated":
        return wrap_text(cue.translation or cue.text, line_width)
    if mode == "bilingual":
        src = wrap_text(cue.text, line_width)
        dst = wrap_text(cue.translation or cue.text, line_width)
        return f"{src}\n{dst}" if dst and dst != src else src
    raise ValueError(mode)


def write_srt(cues: Sequence[Cue], path: str | Path, mode: str = "translated", line_width: int = 36) -> None:
    blocks = []
    for i, cue in enumerate(cues, 1):
        text = _cue_text(cue, mode, line_width)
        blocks.append(
            f"{i}\n{format_timestamp(cue.start)} --> {format_timestamp(cue.end)}\n{text}\n"
        )
    Path(path).write_text("\n".join(blocks), encoding="utf-8")


def _ass_time(seconds: float) -> str:
    seconds = max(0.0, seconds)
    cs = int(round(seconds * 100))
    h, cs = divmod(cs, 360_000)
    m, cs = divmod(cs, 6000)
    s, cs = divmod(cs, 100)
    return f"{h}:{m:02d}:{s:02d}.{cs:02d}"


def write_ass(
    cues: Sequence[Cue],
    path: str | Path,
    mode: str = "translated",
    line_width: int = 36,
    opacity: float = 0.75,
    font_size: int = 48,
) -> None:
    alpha = max(0, min(255, int(round((1.0 - max(0.0, min(1.0, opacity))) * 255))))
    header = f"""[Script Info]
ScriptType: v4.00+
PlayResX: 1920
PlayResY: 1080
WrapStyle: 0
ScaledBorderAndShadow: yes

[V4+ Styles]
Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
Style: Default,Noto Sans CJK SC,{font_size},&H00FFFFFF,&H000000FF,&H00000000,&H{alpha:02X}000000,0,0,0,0,100,100,0,0,3,1,0,2,60,60,40,1

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
"""
    events = []
    for cue in cues:
        text = _cue_text(cue, mode, line_width).replace("\n", r"\N")
        text = text.replace("{", r"\{").replace("}", r"\}")
        events.append(
            f"Dialogue: 0,{_ass_time(cue.start)},{_ass_time(cue.end)},Default,,0,0,0,,{text}"
        )
    Path(path).write_text(header + "\n".join(events) + "\n", encoding="utf-8")


def write_json(cues: Sequence[Cue], path: str | Path, meta: dict | None = None) -> None:
    payload = {"meta": meta or {}, "cues": [asdict(c) for c in cues]}
    Path(path).write_text(json.dumps(payload, ensure_ascii=False, indent=2), encoding="utf-8")


def extract_audio(input_path: str | Path, wav_path: str | Path) -> None:
    ffmpeg = shutil.which("ffmpeg")
    if not ffmpeg:
        raise RuntimeError("未找到 ffmpeg，请先安装并加入 PATH。")
    cmd = [
        ffmpeg, "-y", "-hide_banner", "-loglevel", "error",
        "-i", str(input_path), "-vn", "-map", "0:a:0?",
        "-ac", "1", "-ar", "16000", "-c:a", "pcm_s16le", str(wav_path),
    ]
    subprocess.run(cmd, check=True)


def _segment_words(seg) -> list[Word]:
    out: list[Word] = []
    words = getattr(seg, "words", None) or []
    if words:
        for w in words:
            text = getattr(w, "word", None) or getattr(w, "text", "")
            out.append(Word(str(text), float(w.start), float(w.end), float(getattr(w, "probability", 1.0) or 1.0)))
    else:
        # 没有词级时间戳时，按字符数比例切分整段，作为降级方案。
        text = str(getattr(seg, "text", "")).strip()
        if text:
            n = max(1, len(text))
            step = max(0.1, (float(seg.end) - float(seg.start)) / n)
            for i, ch in enumerate(text):
                out.append(Word(ch, float(seg.start) + i * step, float(seg.start) + (i + 1) * step))
    return out


def transcribe(
    wav_path: str | Path,
    model_size: str = "small",
    device: str = "auto",
    compute_type: str = "auto",
    language: str | None = None,
) -> tuple[list[Word], dict]:
    try:
        from faster_whisper import WhisperModel
    except ImportError as exc:
        raise RuntimeError("需要 faster-whisper：pip install faster-whisper") from exc

    if device == "auto":
        try:
            import ctranslate2

            device = "cuda" if ctranslate2.get_cuda_device_count() > 0 else "cpu"
        except Exception:
            device = "cpu"
    if compute_type == "auto":
        compute_type = "float16" if device == "cuda" else "int8"

    model = WhisperModel(model_size, device=device, compute_type=compute_type)
    segments, info = model.transcribe(
        str(wav_path),
        language=language or None,
        word_timestamps=True,
        vad_filter=True,
        vad_parameters={"min_silence_duration_ms": 500},
        beam_size=5,
        condition_on_previous_text=False,
    )
    words: list[Word] = []
    for seg in segments:
        words.extend(_segment_words(seg))
    meta = {
        "language": getattr(info, "language", None),
        "language_probability": getattr(info, "language_probability", None),
        "duration": getattr(info, "duration", None),
        "model": model_size,
        "device": device,
        "compute_type": compute_type,
    }
    return words, meta


def _post_json(url: str, payload: dict, api_key: str, timeout: int = 120) -> dict:
    body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
    req = urllib.request.Request(
        url,
        data=body,
        headers={
            "Content-Type": "application/json",
            "Authorization": f"Bearer {api_key}",
        },
        method="POST",
    )
    last_err: Exception | None = None
    for attempt in range(4):
        try:
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as exc:
            detail = exc.read().decode("utf-8", "replace")[:500]
            last_err = RuntimeError(f"HTTP {exc.code}: {detail}")
            if exc.code not in (429, 500, 502, 503, 504):
                raise last_err
        except (urllib.error.URLError, TimeoutError) as exc:
            last_err = exc
        time.sleep(1.5 * (attempt + 1))
    raise RuntimeError(f"DeepSeek 请求失败：{last_err}")


def _parse_translations(content: str) -> dict[int, str]:
    content = content.strip()
    if content.startswith("\x60\x60\x60"):
        content = re.sub(r"^\x60{3}(?:json)?\s*", "", content)
        content = re.sub(r"\s*\x60{3}$", "", content)
    start, end = content.find("{"), content.rfind("}")
    if start >= 0 and end > start:
        content = content[start:end + 1]
    data = json.loads(content)
    items = data.get("translations", data) if isinstance(data, dict) else data
    if not isinstance(items, list):
        raise ValueError("返回 JSON 中没有 translations 数组")
    out: dict[int, str] = {}
    for item in items:
        if not isinstance(item, dict):
            continue
        try:
            idx = int(item.get("id"))
        except (TypeError, ValueError):
            continue
        text = item.get("zh") or item.get("text") or item.get("translation") or ""
        out[idx] = clean_text(str(text))
    return out


def translate_cues(
    cues: Sequence[Cue],
    api_key: str,
    model: str = "deepseek-flash",
    base_url: str = "https://api.deepseek.com",
    batch_size: int = 20,
    glossary: dict[str, str] | None = None,
    target: str = "简体中文",
    cps: float = 9.0,
) -> None:
    """原地写入 cue.translation。按批发送，保留上下文和术语表。"""
    glossary = glossary or {}
    url = base_url.rstrip("/") + "/chat/completions"
    for start in range(0, len(cues), batch_size):
        batch = list(cues[start:start + batch_size])
        max_chars = max(8, min(40, int(min(c.duration for c in batch) * cps)))
        context_before = " ".join(c.text for c in cues[max(0, start - 2):start])
        context_after = " ".join(c.text for c in cues[start + batch_size:start + batch_size + 2])
        glossary_text = "\n".join(f"- {k} => {v}" for k, v in glossary.items()) or "（无）"
        system = (
            "你是专业的影视字幕译者。把用户给出的字幕逐条翻译成目标语言。"
            "只输出 JSON，不要解释、不要 Markdown。"
        )
        user = f"""目标语言：{target}
术语表：
{glossary_text}

上文（不要翻译）：{context_before or "（无）"}
下文（不要翻译）：{context_after or "（无）"}

请翻译以下 {len(batch)} 条字幕：
{json.dumps([{"id": c.id, "text": c.text} for c in batch], ensure_ascii=False, indent=2)}

输出格式必须严格为：
{{"translations":[{{"id":1,"zh":"译文"}}]}}

要求：
1. id 与输入一一对应，不得增删、合并或拆分条目。
2. 译文口语化、简洁，符合影视字幕习惯；保留人名、数字、专有名词。
3. 每条尽量不超过 {max_chars} 个汉字；超出时优先压缩，不要额外解释。
4. 不要输出原文，不要添加引号或括号说明。"""
        payload = {
            "model": model,
            "messages": [{"role": "system", "content": system}, {"role": "user", "content": user}],
            "response_format": {"type": "json_object"},
            "temperature": 0.25,
            "max_tokens": 4096,
        }
        data = _post_json(url, payload, api_key)
        content = data["choices"][0]["message"]["content"]
        try:
            mapping = _parse_translations(content)
        except Exception as exc:
            raise RuntimeError(f"翻译结果解析失败：{exc}\n原始内容：{content[:800]}") from exc

        missing = [c for c in batch if c.id not in mapping or not mapping[c.id]]
        if missing:
            # 对缺失条目逐条重试一次，避免整批作废。
            for cue in missing:
                one_payload = dict(payload)
                one_payload["messages"] = [
                    {"role": "system", "content": system},
                    {"role": "user", "content": f"把下面这条字幕翻译成{target}，只输出 JSON：{{\"translations\":[{{\"id\":{cue.id},\"zh\":\"...\"}}]}}\n{cue.text}"},
                ]
                one_data = _post_json(url, one_payload, api_key)
                one_map = _parse_translations(one_data["choices"][0]["message"]["content"])
                if one_map.get(cue.id):
                    mapping[cue.id] = one_map[cue.id]
        for cue in batch:
            cue.translation = mapping.get(cue.id, "") or cue.text
        print(f"  翻译进度：{min(start + batch_size, len(cues))}/{len(cues)}", flush=True)


def summarize(cues: Sequence[Cue]) -> dict:
    if not cues:
        return {"cues": 0}
    durations = [c.duration for c in cues]
    widths = [display_width(c.text) for c in cues]
    return {
        "cues": len(cues),
        "duration": round(max(c.end for c in cues), 2),
        "avg_duration": round(sum(durations) / len(durations), 2),
        "max_width": max(widths),
        "max_cps": round(max((display_width(c.translation or c.text) / max(0.2, c.duration)) for c in cues), 1),
    }


def _parse_glossary(pairs: Sequence[str]) -> dict[str, str]:
    out: dict[str, str] = {}
    for pair in pairs:
        if "=" in pair:
            k, v = pair.split("=", 1)
            out[k.strip()] = v.strip()
    return out


def cmd_run(args: argparse.Namespace) -> int:
    src = Path(args.input)
    if not src.exists():
        print(f"输入不存在：{src}", file=sys.stderr)
        return 2
    outdir = Path(args.outdir)
    outdir.mkdir(parents=True, exist_ok=True)
    stem = src.stem

    with tempfile.TemporaryDirectory(prefix="subflow_") as tmp:
        wav = Path(tmp) / "audio.wav"
        print(f"[1/4] 抽取音频：{src.name}")
        extract_audio(src, wav)
        print(f"[2/4] 语音识别（{args.model}）……")
        words, asr_meta = transcribe(
            wav, model_size=args.model, device=args.device,
            compute_type=args.compute_type, language=args.language,
        )
    print(f"      识别语言：{asr_meta.get('language')}，词数：{len(words)}")
    cues = build_cues(words, max_width=args.max_width, max_dur=args.max_dur, min_dur=args.min_dur)
    if not cues:
        print("没有识别到语音。", file=sys.stderr)
        return 3

    if args.translate:
        api_key = args.api_key or os.environ.get("DEEPSEEK_API_KEY", "")
        if not api_key:
            print("需要 --api-key 或环境变量 DEEPSEEK_API_KEY。", file=sys.stderr)
            return 4
        print(f"[3/4] 翻译 {len(cues)} 条字幕（{args.model_translate}）……")
        translate_cues(
            cues, api_key=api_key, model=args.model_translate,
            base_url=args.base_url, batch_size=args.batch_size,
            glossary=_parse_glossary(args.glossary), cps=args.cps,
        )
    else:
        for c in cues:
            c.translation = c.text
        print("[3/4] 跳过翻译")

    print("[4/4] 写出文件……")
    source_srt = outdir / f"{stem}.source.srt"
    zh_srt = outdir / f"{stem}.zh.srt"
    bi_srt = outdir / f"{stem}.bilingual.srt"
    write_srt(cues, source_srt, "source", args.max_width)
    write_srt(cues, zh_srt, "translated", args.max_width)
    write_srt(cues, bi_srt, "bilingual", args.max_width)
    write_json(cues, outdir / f"{stem}.json", {"source": str(src), "asr": asr_meta, "summary": summarize(cues)})
    if args.ass:
        write_ass(cues, outdir / f"{stem}.zh.ass", "translated", args.max_width, args.opacity)
    print(json.dumps(summarize(cues), ensure_ascii=False, indent=2))
    print(f"输出目录：{outdir.resolve()}")
    return 0


def cmd_demo(args: argparse.Namespace) -> int:
    words = [
        Word("Hello", 0.20, 0.45), Word(" everyone", 0.45, 0.80), Word(",", 0.80, 0.82),
        Word(" welcome", 0.95, 1.25), Word(" to", 1.25, 1.35), Word(" SubFlow", 1.35, 1.75), Word(".", 1.75, 1.78),
        Word("今天", 2.20, 2.45), Word("我们", 2.45, 2.65), Word("测试", 2.65, 2.95),
        Word("一个", 2.95, 3.20), Word("很长的", 3.20, 3.55), Word("中文字幕", 3.55, 3.95),
        Word("断句", 3.95, 4.25), Word("例子", 4.25, 4.50), Word("。", 4.50, 4.55),
        Word("This", 4.90, 5.15), Word(" is", 5.15, 5.30), Word(" the", 5.30, 5.45),
        Word(" second", 5.45, 5.75), Word(" sentence", 5.75, 6.10), Word(",", 6.10, 6.12),
        Word(" with", 6.20, 6.40), Word(" more", 6.40, 6.65), Word(" words", 6.65, 6.95),
        Word(" to", 6.95, 7.05), Word(" force", 7.05, 7.30), Word(" a", 7.30, 7.38),
        Word(" split", 7.38, 7.75), Word(".", 7.75, 7.78),
    ]
    cues = build_cues(words, max_width=args.max_width, max_dur=3.0, min_dur=0.8)
    for c in cues:
        c.translation = f"【演示译文】{c.text}"
    outdir = Path(args.outdir)
    outdir.mkdir(parents=True, exist_ok=True)
    write_srt(cues, outdir / "demo.source.srt", "source", args.max_width)
    write_srt(cues, outdir / "demo.zh.srt", "translated", args.max_width)
    write_srt(cues, outdir / "demo.bilingual.srt", "bilingual", args.max_width)
    write_ass(cues, outdir / "demo.zh.ass", "translated", args.max_width, args.opacity)
    write_json(cues, outdir / "demo.json", {"demo": True, "summary": summarize(cues)})
    print(json.dumps(summarize(cues), ensure_ascii=False, indent=2))
    print(f"演示输出：{outdir.resolve()}")
    return 0


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(description="SubFlow P0 subtitle pipeline")
    sub = p.add_subparsers(dest="cmd", required=True)
    run = sub.add_parser("run", help="处理一个视频/音频文件")
    run.add_argument("input")
    run.add_argument("--outdir", default="out")
    run.add_argument("--model", default="small", help="faster-whisper 模型：tiny/base/small/medium/large-v3")
    run.add_argument("--device", default="auto", choices=["auto", "cpu", "cuda"])
    run.add_argument("--compute-type", default="auto")
    run.add_argument("--language", default=None, help="源语言代码，如 en/ja；默认自动检测")
    run.add_argument("--translate", action="store_true")
    run.add_argument("--api-key", default="")
    run.add_argument("--base-url", default="https://api.deepseek.com")
    run.add_argument("--model-translate", default="deepseek-flash")
    run.add_argument("--batch-size", type=int, default=20)
    run.add_argument("--glossary", action="append", default=[], help="术语，如 人名=译名，可重复")
    run.add_argument("--cps", type=float, default=9.0, help="目标每秒汉字数，用于提示最大长度")
    run.add_argument("--max-width", type=int, default=36, help="每行显示列宽，36≈18 个汉字")
    run.add_argument("--max-dur", type=float, default=7.0)
    run.add_argument("--min-dur", type=float, default=0.9)
    run.add_argument("--ass", action="store_true")
    run.add_argument("--opacity", type=float, default=0.75)
    run.set_defaults(func=cmd_run)

    demo = sub.add_parser("demo", help="不依赖 ffmpeg/ASR 的断句演示")
    demo.add_argument("--outdir", default="demo_out")
    demo.add_argument("--max-width", type=int, default=36)
    demo.add_argument("--opacity", type=float, default=0.75)
    demo.set_defaults(func=cmd_demo)
    return p


def main(argv: Sequence[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    return int(args.func(args))


if __name__ == "__main__":
    raise SystemExit(main())
