"""Offline song-to-song similarity calculations."""

from collections import Counter, defaultdict
from itertools import combinations, groupby
from math import sqrt
from operator import itemgetter


def itemcf_neighbors(interactions, top, minimum_support):
    """Score weighted user profiles sorted by user ID, with at most one row per song."""
    squared_norms = Counter()
    contributions = Counter()
    support = Counter()

    for _, profile in groupby(interactions, key=itemgetter(0)):
        weighted_songs = sorted((song_id, float(weight)) for _, song_id, weight in profile)
        for song_id, weight in weighted_songs:
            squared_norms[song_id] += weight * weight
        for (left, first), (right, second) in combinations(weighted_songs, 2):
            pair = (left, right)
            contributions[pair] += first * second
            support[pair] += 1

    neighbors = defaultdict(list)
    for (left, right), dot_product in contributions.items():
        if support[(left, right)] >= minimum_support:
            score = min(1.0, dot_product / sqrt(squared_norms[left] * squared_norms[right]))
            neighbors[left].append((right, score))
            neighbors[right].append((left, score))

    return {
        song_id: sorted(items, key=lambda item: (-item[1], item[0]))[:top]
        for song_id, items in sorted(neighbors.items())
    }


def semantic_document(song, extra):
    """Build a bounded document from catalog fields, local tags and a lyric excerpt."""
    song_id, name, artist, genre, album, raw_lyric = song
    annotations = extra.get(str(song_id), {})
    metadata = (name, artist, genre, album)
    mood_tags = ("安静", "舒缓", "温柔", "轻快", "欢快", "励志", "伤感", "忧伤", "热烈")
    mood = annotations.get("mood") or " ".join(
        tag for tag in mood_tags if any(tag in (value or "") for value in metadata)
    )
    lyric_lines = [line.strip() for line in (raw_lyric or "").splitlines() if line.strip()]
    summary = annotations.get("lyricSummary") or " ".join(lyric_lines[:2])
    fields = (
        ("歌名", name), ("歌手", artist), ("风格", genre), ("专辑", album),
        ("情绪", mood), ("歌词摘要", summary),
    )
    return " ".join(
        f"{label}：{clean}" for label, value in fields
        if (clean := " ".join((value or "").split())[:160])
    )


def semantic_neighbors(song_ids, vectors, top):
    """Calculate cosine similarities in small blocks and keep positive top matches."""
    import numpy as np

    if not song_ids:
        return {}
    matrix = np.asarray(vectors, dtype=np.float32)
    if matrix.ndim != 2 or len(matrix) != len(song_ids) or matrix.shape[1] == 0:
        raise ValueError("The embedding model must return one vector per song")
    if not np.isfinite(matrix).all():
        raise ValueError("The embedding model returned a non-finite vector")

    norms = np.linalg.norm(matrix, axis=1)
    valid = norms > 0
    if not valid.any():
        return {}
    ids = np.asarray(song_ids)[valid]
    unit_vectors = matrix[valid] / norms[valid, None]
    neighbors = {}
    for start in range(0, len(ids), 128):
        blocks = unit_vectors[start:start + 128] @ unit_vectors.T
        for offset, scores in enumerate(blocks):
            index = start + offset
            scores[index] = -1
            ranked = np.lexsort((ids, -scores))[:top]
            items = [
                (int(ids[other]), min(1.0, float(scores[other])))
                for other in ranked if scores[other] > 0
            ]
            if items:
                neighbors[int(ids[index])] = items
    return neighbors
