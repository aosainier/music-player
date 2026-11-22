"""第一阶段 CLI：歌曲 + 已知正确歌词 -> 逐句 start/end + LRC."""
import argparse
import json
import re
import subprocess
import sys
import tempfile
import os


def run(cmd, timeout=None):
    # timeout 由调用方按场景传入（FastAPI 入口传，避免 ffmpeg 挂起拖垮 uvicorn）；
    # CLI/worker 链路保持默认不设限（worker 由 Java 侧 900 秒超时统一管控）。
    r = subprocess.run(cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=timeout)
    if r.returncode != 0:
        raise RuntimeError(r.stderr.decode("utf-8", "ignore")[-2000:])
    return r


def check_ffmpeg():
    for bin_ in ("ffmpeg", "ffprobe"):
        try:
            run([bin_, "-version"])
        except Exception:
            print(f"找不到 {bin_}，请安装 FFmpeg 并加入 PATH", file=sys.stderr)
            sys.exit(3)


def to_wav(src, dst, timeout=None):
    run(["ffmpeg", "-y", "-v", "error", "-i", src, "-ac", "1", "-ar", "16000", "-c:a", "pcm_s16le", dst],
        timeout=timeout)


def probe_duration(audio_path):
    try:
        r = run(["ffprobe", "-v", "error", "-show_entries", "format=duration",
                 "-of", "default=noprint_wrappers=1:nokey=1", audio_path])
        return float(r.stdout.decode().strip())
    except Exception:
        return 0.0


_TRAD2SIMP = str.maketrans({
    "難": "难", "興": "兴", "戀": "恋", "愛": "爱", "幾": "几", "時": "时",
    "過": "过", "還": "还", "們": "们", "説": "说", "話": "话", "為": "为",
    "現": "现", "這": "这", "個": "个", "擁": "拥", "樂": "乐", "歡": "欢",
    "對": "对", "來": "来", "讓": "让", "聽": "听", "開": "开", "關": "关",
    "無": "无", "與": "与", "發": "发", "業": "业", "裡": "里", "麼": "么",
    "廣": "广", "緊": "紧", "綵": "彩", "勸": "劝", "準": "准", "閒": "闲",
})

_CC = None

def trad_to_simp(s):
    global _CC
    if _CC is None:
        try:
            from opencc import OpenCC
            _CC = OpenCC("t2s")
        except Exception:
            _CC = False
    if _CC:
        try:
            return _CC.convert(s)
        except Exception:
            pass
    return s.translate(_TRAD2SIMP)


def norm(s):
    s = trad_to_simp(s or "")
    s = re.sub(r"\s+", "", s)
    s = re.sub(r"[^\w\u4e00-\u9fff\u3040-\u30ff\uac00-\ud7af]", "", s)
    return s.lower()


def _collect_words(segments):
    words, raw_segments = [], []
    seg_count, seg_chars = 0, 0
    last_end = 0.0
    for seg in segments:
        seg_count += 1
        seg_chars += len(norm(seg.text or ""))
        last_end = max(last_end, float(getattr(seg, "end", 0) or 0))
        raw_segments.append(seg)
        for w in (seg.words or []):
            t = norm(getattr(w, "word", "") or "")
            if t:
                words.append({"ch": t, "start": float(w.start), "end": float(w.end)})
    return words, seg_count, seg_chars, raw_segments, last_end


def _synth_words_from_segments(raw_segments):
    words = []
    for seg in raw_segments:
        key = norm(seg.text or "")
        if not key:
            continue
        dur = max(float(seg.end) - float(seg.start), 0.01)
        per = dur / len(key)
        for i, ch in enumerate(key):
            words.append({"ch": ch, "start": float(seg.start) + per * i,
                          "end": float(seg.start) + per * (i + 1)})
    return words


def transcribe_words(wav_path, model_name, use_vad, enough_chars=0, model=None):
    # model 参数允许调用方传入已加载实例（FastAPI 进程内单例），避免每请求重复加载；
    # 缺省时保持原行为：函数内现场加载（CLI/Java worker 链路）。
    if model is None:
        try:
            from faster_whisper import WhisperModel
        except ImportError:
            print("未安装 faster-whisper。请 pip install faster-whisper 后重试；仅链路测试可用 --allow-mock。", file=sys.stderr)
            sys.exit(4)
        print(f"加载 faster-whisper 模型: {model_name} ...", file=sys.stderr)
        try:
            model = WhisperModel(model_name, device="cpu", compute_type="int8")
        except Exception as e:
            print(f"模型加载失败({model_name}): {e}", file=sys.stderr)
            sys.exit(4)

    diag = {"attempts": []}

    def one_pass(vad_filter, label):
        # 歌曲默认不用 VAD(伴奏会被当静音切掉)；condition_on_previous_text=False 防 tiny 复读/截断
        segments, info = model.transcribe(
            wav_path, language="zh", word_timestamps=True,
            vad_filter=vad_filter, condition_on_previous_text=False,
            no_speech_threshold=0.6, compression_ratio_threshold=2.4,
            vad_parameters={"min_silence_duration_ms": 500} if vad_filter else None,
        )
        words, seg_count, seg_chars, raw, last_end = _collect_words(segments)
        synth = False
        if not words and seg_chars > 0:
            words = _synth_words_from_segments(raw)
            synth = True
        stream_len = sum(len(w["ch"]) for w in words)
        rec = {"pass": label, "vad": vad_filter, "segments": seg_count,
               "seg_chars": seg_chars, "words": len(words), "stream_chars": stream_len,
               "last_end": round(last_end, 2), "synth_from_segment": synth,
               "lang": getattr(info, "language", "?"),
               "lang_prob": round(float(getattr(info, "language_probability", 0) or 0), 3)}
        diag["attempts"].append(rec)
        print(f"转写[{label}]: segments={seg_count} seg_chars={seg_chars} words={len(words)} "
              f"stream={stream_len} last_end={last_end:.1f}s synth={synth} lang={rec['lang']}/{rec['lang_prob']}",
              file=sys.stderr)
        return words, stream_len

    # 首次按用户选择跑；歌曲默认 --vad off。若覆盖率可疑(<歌词字数)则自动补跑另一路，取更长者
    words, stream_len = one_pass(use_vad, "vad" if use_vad else "no-vad")
    if enough_chars > 0 and stream_len >= enough_chars:
        # 首路已覆盖参考词全部字数，第二路只会白烧一遍 CPU（medium 轮成本可观）
        print(f"首路字数已足(stream={stream_len} >= {enough_chars})，跳过第二路", file=sys.stderr)
        diag["final_words"] = len(words)
        diag["final_stream_chars"] = stream_len
        return words, diag
    words2, s2 = one_pass(not use_vad, "no-vad" if use_vad else "vad")
    if s2 > stream_len:
        words, stream_len = words2, s2
        print(f"采用更长一路(stream={s2})", file=sys.stderr)
    else:
        print(f"保留首路(stream={stream_len})", file=sys.stderr)
    # 把没选中的也留下，diag 里能看到两路对比
    diag["final_words"] = len(words)
    diag["final_stream_chars"] = stream_len
    return words, diag


def mock_distribute(lines, total):
    weights = [max(len(t.strip()), 1) for t in lines]
    start = total * 0.05 if total > 0 else 0.0
    span = total * 0.90 if total > 0 else len(lines) * 4.0
    total_w = sum(weights)
    out, taken = [], 0.0
    for i, text in enumerate(lines):
        dur = span * weights[i] / total_w
        s = start + taken
        out.append({"text": text, "start": round(s, 2), "end": round(s + dur, 2)})
        taken += dur
    return out


def _anchor_one(key, stream, start_pos, fuzzy):
    """在 stream 上锚定一行，返回 (at, end_at)。顺序：整句精确 -> 逐字顺序 -> 模糊窗口。
    调用方先试 pos 之后，失败再从 0 重试(副歌重复时第二遍回到前面找)。"""
    import difflib
    at = stream.find(key, start_pos)
    if at >= 0:
        return at, at + len(key) - 1
    cur, first, last, ok = start_pos, None, None, True
    for ch in key:
        nxt = stream.find(ch, cur)
        if nxt < 0:
            ok = False
            break
        if first is None:
            first = nxt
        last = nxt
        cur = nxt + 1
    if ok:
        return first, last
    best, best_r = -1, 0.0
    win = max(len(key) * 3, len(key) + 40)
    seg = stream[start_pos:start_pos + win]
    for i in range(0, max(len(seg) - len(key) + 1, 1)):
        r = difflib.SequenceMatcher(None, key, seg[i:i + len(key)]).ratio()
        if r > best_r:
            best_r, best = r, start_pos + i
    if best_r >= fuzzy:
        return best, best + len(key) - 1
    return -1, -1


def align_lines(lines, words, fuzzy=0.4):
    norm_chars, owner = [], []
    for idx, w in enumerate(words):
        for ch in norm(w["ch"]):
            norm_chars.append(ch)
            owner.append(idx)
    stream = "".join(norm_chars)
    out, pos = [], 0
    for text in lines:
        key = norm(text)
        if not key:
            out.append({"text": text, "start": None, "end": None})
            continue
        at, end_at = _anchor_one(key, stream, pos, fuzzy)
        if at < 0 and pos > 0:
            # 副歌重复：ASR 短于歌词时回绕从头找，避免后半首全 null
            at, end_at = _anchor_one(key, stream, 0, fuzzy)
        if at < 0:
            out.append({"text": text, "start": None, "end": None})
            continue
        w0 = words[owner[at]]
        w1 = words[owner[min(end_at, len(owner) - 1)]]
        out.append({"text": text, "start": round(w0["start"], 2), "end": round(w1["end"], 2)})
        pos = end_at + 1
    return out, stream


def to_lrc(items):
    def fmt(s):
        m = int(s // 60)
        return f"[{m:02d}:{(s - m * 60):05.2f}]"
    out = []
    for it in items:
        if it["start"] is None:
            continue
        out.append(f"{fmt(it['start'])}{it['text']}")
    return "\n".join(out)


def parse_lrc(path):
    pat = re.compile(r"\[(\d+):(\d+(?:\.\d+)?)\]")
    items = []
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line:
                continue
            m = pat.search(line)
            if not m:
                raise ValueError(f"无法解析 LRC 行: {line[:80]}")
            mm, ss = int(m.group(1)), float(m.group(2))
            text = pat.sub("", line).strip()
            items.append({"text": text, "start": round(mm * 60 + ss, 2)})
    return items


def check_ground_truth(gt_items, lines, duration):
    errors = []
    if len(gt_items) != len(lines):
        errors.append(f"行数不一致: GT={len(gt_items)} lyrics={len(lines)}")
    n = min(len(gt_items), len(lines))
    for i in range(n):
        if norm(gt_items[i]["text"]) != norm(lines[i]):
            errors.append(f"第{i+1}行歌词不一致: GT={gt_items[i]['text'][:20]} lyrics={lines[i][:20]}")
    for i, g in enumerate(gt_items):
        if g["start"] < 0:
            errors.append(f"第{i+1}行时间<0: {g['start']}")
        if duration > 0 and g["start"] >= duration:
            errors.append(f"第{i+1}行时间超过音频长度: {g['start']} >= {duration:.2f}")
        if i > 0 and not (gt_items[i]["start"] > gt_items[i-1]["start"]):
            errors.append(f"第{i+1}行时间未递增: {gt_items[i-1]['start']} -> {g['start']}")
    return errors


def run_ground_truth(gt_items, lines, duration):
    items = []
    for i, text in enumerate(lines):
        s = gt_items[i]["start"]
        e = round(gt_items[i+1]["start"], 2) if i + 1 < len(gt_items) else round(duration, 2)
        items.append({"text": text, "start": s, "end": e})
    return items


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--audio", required=True)
    ap.add_argument("--lyrics", required=True)
    ap.add_argument("--out", default="result")
    ap.add_argument("--model", default=os.environ.get("ALIGN_MODEL", "small"))
    ap.add_argument("--fuzzy", type=float, default=0.4)
    ap.add_argument("--vad", action="store_true", help="首遍使用 VAD(默认关闭，歌曲伴奏易被切掉)")
    ap.add_argument("--ground-truth", default=None, help="Ground Truth LRC 路径，提供则直接使用其时间，不调用 whisper")
    ap.add_argument("--allow-mock", action="store_true")
    args = ap.parse_args()

    with open(args.lyrics, encoding="utf-8") as f:
        lines = [ln.strip() for ln in f if ln.strip()]
    if not lines:
        print("lyrics.txt 为空", file=sys.stderr)
        sys.exit(2)

    check_ffmpeg()
    if args.ground_truth:
        try:
            gt_items = parse_lrc(args.ground_truth)
        except Exception as e:
            print(f"Ground Truth 解析失败: {e}", file=sys.stderr)
            sys.exit(2)
        if len(gt_items) == 0:
            print("Ground Truth 解析得到 0 行", file=sys.stderr)
            sys.exit(2)
        duration = probe_duration(args.audio)
        errors = check_ground_truth(gt_items, lines, duration)
        if errors:
            for e in errors:
                print(f"Ground Truth 校验失败: {e}", file=sys.stderr)
            sys.exit(2)
        items = run_ground_truth(gt_items, lines, duration)
        payload = {"mock": False, "source": "ground_truth",
                   "failed_lines": 0, "lines": items,
                   "diag": {"mode": "ground_truth", "duration": round(duration, 2)}}
    else:
        with tempfile.TemporaryDirectory() as td:
            wav = os.path.join(td, "a.wav")
            to_wav(args.audio, wav)
            try:
                need_chars = sum(len(norm(t)) for t in lines)
                words, diag = transcribe_words(wav, args.model, args.vad, enough_chars=need_chars)
            except SystemExit:
                raise
            except Exception as e:
                if not args.allow_mock:
                    print(f"转写失败且未传 --allow-mock,拒绝均分: {e}", file=sys.stderr)
                    sys.exit(5)
                print(f"转写失败,走 mock 均分(仅测试): {e}", file=sys.stderr)
                words, diag = [], {"transcribe_error": str(e)[:500]}
            if not words:
                if not args.allow_mock:
                    print(f"未得到任何词级时间戳,拒绝均分输出。诊断: {json.dumps(diag, ensure_ascii=False)}", file=sys.stderr)
                    sys.exit(6)
                payload = {"mock": True, "source": "whisper", "lines": mock_distribute(lines, probe_duration(args.audio)), "diag": diag}
            else:
                items, stream = align_lines(lines, words, fuzzy=args.fuzzy)
                failed = sum(1 for it in items if it["start"] is None)
                need = sum(len(norm(t)) for t in lines)
                payload = {"mock": False, "source": "whisper", "model": args.model, "fuzzy": args.fuzzy,
                           "words": len(words),
                           "segments": diag["attempts"][-1]["segments"] if diag.get("attempts") else 0,
                           "stream_chars": len(stream), "need_chars": need,
                           "coverage": round(len(stream) / max(need, 1), 2),
                           "stream_preview": stream[:200],
                           "failed_lines": failed, "lines": items, "diag": diag}
                print(f"诊断: words={len(words)} stream={len(stream)}/{need} "
                      f"coverage={payload['coverage']} preview={stream[:80]}", file=sys.stderr)
                if payload["coverage"] < 1.0:
                    print(f"注意: ASR 字数({len(stream)})少于歌词字数({need})，"
                          f"转写被截断(tiny+歌曲常见)，建议换 base/small 重跑", file=sys.stderr)
                if failed:
                    print(f"警告: {failed}/{len(items)} 行未锚定成功(start=null)", file=sys.stderr)

    with open(args.out + ".json", "w", encoding="utf-8") as f:
        json.dump(payload, f, ensure_ascii=False, indent=2)
    with open(args.out + ".lrc", "w", encoding="utf-8") as f:
        f.write(to_lrc(payload["lines"]) + "\n")
    print(f"done: {args.out}.json(mock={payload['mock']}) + {args.out}.lrc，共 {len(lines)} 句")


if __name__ == "__main__":
    main()
