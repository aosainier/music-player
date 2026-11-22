"""Generate a review draft or validate timing against a trusted lyric reference."""
import importlib
import json
import math
from pathlib import Path
import re
import sys
import tempfile
from difflib import SequenceMatcher

TIMED_LINE = re.compile(r"^\[(\d{1,2}):([0-5]\d)(?:[.:](\d{1,3}))?]\s*(.+)$")
MIN_ANCHOR_COVERAGE = 0.85
MAX_MISSING_RUN = 2
MAX_INTERPOLATION_SPAN = 18.0
MAX_RESCAN_SPAN = 30.0
MAX_RESCAN_GAPS = 3


def embedded_times(text, reference, duration, normalize):
    timestamps = []
    lines = []
    for line in text.splitlines():
        match = TIMED_LINE.fullmatch(line.strip())
        if match:
            minutes, seconds, fraction, words = match.groups()
            timestamps.append(int(minutes) * 60 + int(seconds) + float("0." + (fraction or "0")))
            lines.append(normalize(words))
    if lines == [normalize(line) for line in reference] and valid_times(timestamps, duration):
        return timestamps
    return None


def valid_times(times, duration):
    return bool(times) and all(
        value is not None and math.isfinite(value) and 0 <= value < duration
        and (index == 0 or times[index - 1] < value)
        for index, value in enumerate(times)
    )


def match_times(reference, words, core):
    keys = [core.norm(line) for line in reference]
    owners = []
    stream = []
    for word in words:
        text = core.norm(word["ch"])
        stream.append(text)
        owners.extend([word["start"]] * len(text))

    matcher = SequenceMatcher(None, "".join(keys), "".join(stream), autojunk=False)
    matches = {}
    for block in matcher.get_matching_blocks():
        for offset in range(block.size):
            matches[block.a + offset] = block.b + offset

    times = []
    position = 0
    for key in keys:
        offsets = [matches.get(position + index) for index in range(len(key))]
        position += len(key)
        if offsets and None not in offsets and offsets[-1] - offsets[0] == len(key) - 1:
            start = owners[offsets[0]]
            if not times or next((t for t in reversed(times) if t is not None), -1) < start:
                times.append(start)
                continue
        times.append(None)

    return times


def interior_gaps(times):
    index = 0
    while index < len(times):
        if times[index] is not None:
            index += 1
            continue
        start = index
        while index < len(times) and times[index] is None:
            index += 1
        if start > 0 and index < len(times):
            yield start, index


def rescan_gaps(reference, times, wav, directory, model, core):
    """只重听两侧时间都已匹配的小段，保留原来已匹配的时间点。"""
    result = times.copy()
    scanned = 0
    for start, stop in interior_gaps(times):
        left, right = times[start - 1], times[stop]
        if stop - start > MAX_MISSING_RUN or not 0 < right - left <= MAX_RESCAN_SPAN:
            continue
        if scanned >= MAX_RESCAN_GAPS:
            break
        scanned += 1
        clip = str(Path(directory) / f"gap-{start}.wav")
        try:
            core.run(["ffmpeg", "-y", "-v", "error", "-ss", str(left), "-i", wav,
                      "-t", str(right - left), "-c:a", "pcm_s16le", clip])
            words, _ = core.transcribe_words(clip, model, use_vad=False)
        except (OSError, RuntimeError) as error:
            print(f"歌词缺口重听失败（第 {start + 1} 行）: {error}", file=sys.stderr)
            continue
        recovered = match_times(reference[start:stop], words, core)
        if valid_times(recovered, right - left) and recovered[0] > 0:
            result[start:stop] = [left + time for time in recovered]
    return result


def interpolate_gaps(times):
    result = times.copy()
    anchored = sum(time is not None for time in times)
    if not times or anchored / len(times) < MIN_ANCHOR_COVERAGE:
        return result
    for start, stop in interior_gaps(times):
        if stop - start > MAX_MISSING_RUN:
            continue
        left, right = times[start - 1], times[stop]
        if right - left <= MAX_INTERPOLATION_SPAN:
            step = (right - left) / (stop - start + 1)
            for item in range(start, stop):
                result[item] = left + step * (item - start + 1)
    return result


def render(lines, times, core):
    return core.to_lrc([{"text": line, "start": time} for line, time in zip(lines, times)])


def transcribe_draft(wav, model_name):
    from faster_whisper import WhisperModel

    model = WhisperModel(model_name, device="cpu", compute_type="int8")
    segments, _ = model.transcribe(str(wav))
    return [{"text": segment.text.strip(), "start": segment.start}
            for segment in segments if segment.text.strip()]


def generate(request, core):
    audio = request["audio"]
    duration = core.probe_duration(audio)
    reference = [line.strip() for line in request["reference"].splitlines() if line.strip()]
    if reference:
        times = embedded_times(request["embedded"], reference, duration, core.norm)
        if times is not None:
            return {"verified": True, "lrc": render(reference, times, core)}

    with tempfile.TemporaryDirectory() as directory:
        wav = str(Path(directory) / "song.wav")
        core.to_wav(audio, wav)
        if reference:
            # 参考词字数已知：首路转写字数达标即跳过第二路，省一半转写时间
            need_chars = sum(len(core.norm(line)) for line in reference)
            words, _ = core.transcribe_words(wav, request["model"], use_vad=False,
                                             enough_chars=need_chars)
            times = match_times(reference, words, core)
            times = rescan_gaps(reference, times, wav, directory, request["model"], core)
            times = interpolate_gaps(times)
            verified = valid_times(times, duration) and valid_times(
                [round(time, 2) for time in times], duration
            )
            return {"verified": verified, "lrc": render(reference, times, core)}
        return {"verified": False, "lrc": core.to_lrc(transcribe_draft(wav, request["model"]))}


def main():
    alignment_dir, request_file, response_file = sys.argv[1:]
    sys.path.insert(0, alignment_dir)
    core = importlib.import_module("align")
    request = json.loads(Path(request_file).read_text(encoding="utf-8"))
    result = generate(request, core)
    Path(response_file).write_text(json.dumps(result, ensure_ascii=False), encoding="utf-8")


if __name__ == "__main__":
    main()
