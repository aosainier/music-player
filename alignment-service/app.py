"""Forced-alignment FastAPI（第二阶段）: POST /align。

对接 align.py 的 whisper 词级时间戳 + 逐句锚定方案。
Java 端按返回 lines 的顺序逐行回填文本，因此这里保证 lines 数量、
顺序与请求 lyrics 完全一致；锚定失败的行用相邻行插值补时间戳，
而不是返回 null（Java 会把 null 当 0.0 解析，导致歌词跳到开头）。

注意：这是本机调试入口（默认仅绑定 127.0.0.1），主链路由 Java worker 调用
whisper/lyric_job.py，不经过本服务。
"""
import logging
import os
import tempfile
import threading
from typing import List, Optional

from pydantic import BaseModel
from fastapi import FastAPI, HTTPException

import align as core

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger("align-app")

app = FastAPI(title="lyric-alignment-service")

MODEL = os.environ.get("ALIGN_MODEL", "small")
FUZZY = float(os.environ.get("ALIGN_FUZZY", "0.4"))

# ffmpeg 转码兜底超时（秒）：防止异常输入导致 ffmpeg 挂起、请求永久占用线程。
FFMPEG_TIMEOUT_SECONDS = float(os.environ.get("ALIGN_FFMPEG_TIMEOUT", "600"))

_model = None
_model_lock = threading.Lock()


def _get_model():
    """进程内单例加载 faster-whisper 模型。

    模型加载需要数秒到数十秒，每请求重复加载会让并发请求互相拖垮；
    首个请求触发加载并加锁防止并发重复加载，之后全部请求复用。
    """
    global _model
    if _model is None:
        with _model_lock:
            if _model is None:
                from faster_whisper import WhisperModel
                logger.info("加载 faster-whisper 模型: %s", MODEL)
                _model = WhisperModel(MODEL, device="cpu", compute_type="int8")
    return _model


class AlignReq(BaseModel):
    audio_path: str
    lyrics: List[str]
    language: Optional[str] = "zh"


def _fill_missing(items):
    """锚定失败的行（start=None）用前后已锚定行插值，保持行数与顺序不变。"""
    n = len(items)
    for i, it in enumerate(items):
        if it["start"] is not None:
            continue
        prev_end = next((items[j]["end"] for j in range(i - 1, -1, -1)
                         if items[j]["start"] is not None), None)
        next_start = next((items[j]["start"] for j in range(i + 1, n)
                           if items[j]["start"] is not None), None)
        if prev_end is not None and next_start is not None and next_start > prev_end:
            s, e = prev_end, next_start
        elif prev_end is not None:
            s = e = prev_end
        elif next_start is not None:
            s = e = next_start
        else:
            s = e = 0.0
        items[i]["start"] = round(s, 2)
        items[i]["end"] = round(e, 2)
    return items


@app.get("/health")
def health():
    return {"ok": True, "model": MODEL}


@app.post("/align")
def do_align(req: AlignReq):
    lines = [t.strip() for t in (req.lyrics or []) if t and t.strip()]
    if not req.audio_path or not os.path.exists(req.audio_path):
        raise HTTPException(400, "audio_path 不存在")
    if not lines:
        raise HTTPException(400, "lyrics 为空")
    try:
        with tempfile.TemporaryDirectory() as td:
            wav = os.path.join(td, "a.wav")
            core.to_wav(req.audio_path, wav, timeout=FFMPEG_TIMEOUT_SECONDS)
            try:
                words, diag = core.transcribe_words(
                    wav, MODEL, use_vad=False, model=_get_model())
            except SystemExit as e:
                # ffmpeg/faster-whisper 缺失等环境问题：明确失败，不做均分伪装
                return {"success": False, "lines": [],
                        "error": f"转写环境不可用(exit={e.code})，检查 ffmpeg/faster-whisper"}
            if not words:
                return {"success": False, "lines": [],
                        "error": "ASR 未得到任何词级时间戳(转写为空)"}
            items, stream = core.align_lines(lines, words, fuzzy=FUZZY)
    except HTTPException:
        raise
    except Exception:
        # 异常细节（含本机路径/命令行）只进服务端日志，响应只给通用文案，避免泄露环境信息。
        logger.exception("align failed for %s", req.audio_path)
        return {"success": False, "lines": [], "error": "对齐失败，请查看服务端日志"}

    failed = sum(1 for it in items if it["start"] is None)
    items = _fill_missing(items)
    return {
        "success": True,
        "lines": items,
        "lrc": core.to_lrc(items),
        "diag": {"model": MODEL, "words": len(words),
                 "stream_chars": len(stream),
                 "need_chars": sum(len(core.norm(t)) for t in lines),
                 "failed_lines": failed},
    }
