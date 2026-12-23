"""Local natural-language retrieval for the music catalog."""

from contextlib import asynccontextmanager
import logging
import os
from pathlib import Path
from threading import Lock
from time import monotonic

import numpy as np
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

from recommendation.algorithms import semantic_document
from recommendation.build_index import connect_mysql, load_catalog, load_embedding_model, load_metadata

log = logging.getLogger(__name__)


class CatalogSearch:
    def __init__(self, model, max_songs=2000, refresh_seconds=600, metadata=None):
        self.model = model
        self.max_songs = max_songs
        self.refresh_seconds = refresh_seconds
        self.metadata = metadata
        self.lock = Lock()
        self.song_ids = np.empty(0, dtype=np.int64)
        self.vectors = np.empty((0, 0), dtype=np.float32)
        self.refresh_at = 0

    def refresh(self):
        with connect_mysql() as connection:
            songs = load_catalog(connection, self.max_songs)
        extra = load_metadata(self.metadata)
        docs = [semantic_document(song, extra) for song in songs]
        if docs:
            matrix = np.asarray(list(self.model.embed(docs, batch_size=32)), dtype=np.float32)
            if matrix.ndim != 2 or len(matrix) != len(songs) or not np.isfinite(matrix).all():
                raise ValueError("Invalid catalog embeddings")
            norms = np.linalg.norm(matrix, axis=1)
            valid = norms > 0
            self.song_ids = np.asarray([song[0] for song in songs], dtype=np.int64)[valid]
            self.vectors = matrix[valid] / norms[valid, None]
        else:
            self.song_ids = np.empty(0, dtype=np.int64)
            self.vectors = np.empty((0, 0), dtype=np.float32)
        self.refresh_at = monotonic() + self.refresh_seconds

    def search(self, query, limit):
        with self.lock:
            if monotonic() >= self.refresh_at:
                try:
                    self.refresh()
                except Exception:
                    if self.refresh_at == 0:
                        raise
                    log.warning("Catalog refresh failed, retaining last snapshot", exc_info=True)
                    self.refresh_at = monotonic() + 30
            if not len(self.song_ids):
                return []
            vector = np.asarray(next(iter(self.model.query_embed([query]))), dtype=np.float32)
            norm = np.linalg.norm(vector)
            if not np.isfinite(vector).all() or not np.isfinite(norm) or norm <= 0:
                return []
            scores = self.vectors @ (vector / norm)
            ranked = np.lexsort((self.song_ids, -scores))[:limit]
            return [{"songId": int(self.song_ids[i]), "score": min(1.0, float(scores[i]))}
                    for i in ranked if scores[i] > 0]


class SearchRequest(BaseModel):
    query: str = Field(min_length=1, max_length=200)
    limit: int = Field(default=100, ge=1, le=200)


@asynccontextmanager
async def lifespan(app):
    metadata = os.environ.get("RECOMMEND_SEARCH_METADATA")
    max_songs = int(os.environ.get("RECOMMEND_SEARCH_MAX_SONGS", "2000"))
    refresh_seconds = int(os.environ.get("RECOMMEND_SEARCH_REFRESH_SECONDS", "600"))
    if not 1 <= max_songs <= 5000 or not 30 <= refresh_seconds <= 86400:
        raise ValueError("Invalid catalog size or refresh interval")
    search = CatalogSearch(load_embedding_model(), max_songs, refresh_seconds,
                           Path(metadata) if metadata else None)
    search.refresh()
    app.state.search = search
    yield


app = FastAPI(lifespan=lifespan, docs_url=None, redoc_url=None, openapi_url=None)


@app.get("/health")
def health():
    return {"status": "ready", "songs": len(app.state.search.song_ids)}


@app.post("/search")
def search(request: SearchRequest):
    if not request.query.strip():
        raise HTTPException(status_code=400, detail="Query is empty")
    return {"items": app.state.search.search(request.query.strip(), request.limit)}
