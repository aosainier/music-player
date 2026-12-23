"""Build recommendation indexes for the Java API from a local catalog."""

import argparse
from itertools import islice
import json
import os
from pathlib import Path
from uuid import uuid4

from recommendation.algorithms import itemcf_neighbors, semantic_document, semantic_neighbors


KEYS = {
    "itemcf": "recommend:itemcf:v1",
    "semantic": "recommend:semantic:v1",
}
PUBLIC_SONG = "s.audit_status = 'APPROVED' AND s.publish_status = 'ONLINE' AND s.moderation_status = 'NORMAL'"
INTERACTIONS_QUERY = f"""
    WITH signals AS (
        SELECT user_id, song_id, LEAST(COUNT(*), 5) AS weight
        FROM song_play_event
        WHERE created_at BETWEEN DATE_SUB(CURRENT_TIMESTAMP, INTERVAL %s DAY) AND CURRENT_TIMESTAMP
          AND user_id IS NOT NULL AND play_duration > 0
        GROUP BY user_id, song_id

        UNION ALL

        SELECT user_id, song_id, 3 AS weight FROM song_like
    ),
    affinities AS (
        SELECT signals.user_id, signals.song_id, SUM(signals.weight) AS weight
        FROM signals
        JOIN song s ON s.id = signals.song_id
        WHERE {PUBLIC_SONG}
        GROUP BY signals.user_id, signals.song_id
    ),
    ranked AS (
        SELECT user_id, song_id, weight,
               ROW_NUMBER() OVER (PARTITION BY user_id ORDER BY weight DESC, song_id) AS position
        FROM affinities
    )
    SELECT user_id, song_id, weight
    FROM ranked
    WHERE position <= %s
    ORDER BY user_id, position
"""
SONGS_QUERY = f"""
    SELECT s.id, s.name, s.artist, s.genre, s.album, LEFT(lyric.raw_content, 512)
    FROM song s
    LEFT JOIN song_lyric lyric ON lyric.song_id = s.id AND lyric.source = 'manual'
    WHERE {PUBLIC_SONG}
    ORDER BY s.play_count DESC, s.id DESC
    LIMIT %s
"""


def load_metadata(path):
    if path is None:
        return {}
    metadata = json.loads(path.read_text(encoding="utf-8-sig"))
    if not isinstance(metadata, dict) or any(
        not song_id.isdecimal() or not isinstance(values, dict)
        or any(field not in {"mood", "lyricSummary"} or not isinstance(value, str)
               for field, value in values.items())
        for song_id, values in metadata.items()
    ):
        raise ValueError("Metadata must map song IDs to mood and lyricSummary strings")
    return metadata


def build_itemcf(connection, args):
    from pymysql.cursors import SSCursor

    with connection.cursor(SSCursor) as cursor:
        cursor.execute(INTERACTIONS_QUERY, (args.days, args.max_songs_per_user))
        return itemcf_neighbors(cursor, args.top, args.min_support)


def load_catalog(connection, max_songs):
    with connection.cursor() as cursor:
        cursor.execute(SONGS_QUERY, (max_songs,))
        return cursor.fetchall()

def load_embedding_model(local_files_only=False):
    from fastembed import TextEmbedding

    options = {}
    if model_path := os.environ.get("RECOMMEND_EMBEDDING_MODEL_PATH"):
        options["specific_model_path"] = model_path
    return TextEmbedding(
        model_name=os.environ.get("RECOMMEND_EMBEDDING_MODEL", "BAAI/bge-small-zh-v1.5"),
        cache_dir=os.environ.get("RECOMMEND_EMBEDDING_CACHE", "target/recommendation-models"),
        local_files_only=local_files_only
        or os.environ.get("RECOMMEND_LOCAL_FILES_ONLY", "").lower() in {"1", "true"},
        **options,
    )


def build_semantic(connection, args):
    songs = load_catalog(connection, args.max_songs)
    if len(songs) < 2:
        return {}
    extra = load_metadata(args.metadata)
    texts = [semantic_document(song, extra) for song in songs]
    model = load_embedding_model(args.local_files_only)
    vectors = list(model.embed(texts, batch_size=32))
    return semantic_neighbors([song[0] for song in songs], vectors, args.top)


def publish_snapshot(client, key, neighbors, ttl):
    """Publish a complete hash at once; a successful empty rebuild clears stale results."""
    if not neighbors:
        client.delete(key)
        return

    staging_key = f"{key}:build:{uuid4().hex}"
    pending = iter(neighbors.items())
    try:
        while batch := list(islice(pending, 200)):
            fields = {
                str(song_id): json.dumps(
                    [{"songId": other, "score": score} for other, score in items],
                    separators=(",", ":"), allow_nan=False,
                )
                for song_id, items in batch
            }
            with client.pipeline(transaction=True) as pipe:
                pipe.hset(staging_key, mapping=fields)
                pipe.expire(staging_key, ttl)
                pipe.execute()
        client.rename(staging_key, key)
    finally:
        client.delete(staging_key)


def integer_in(minimum, maximum):
    def parse(value):
        number = int(value)
        if not minimum <= number <= maximum:
            raise argparse.ArgumentTypeError(f"Choose a value from {minimum} to {maximum}")
        return number

    return parse


def connect_mysql():
    import pymysql

    return pymysql.connect(
        host=os.environ.get("RECOMMEND_MYSQL_HOST", "127.0.0.1"),
        port=int(os.environ.get("RECOMMEND_MYSQL_PORT", "3306")),
        user=os.environ["RECOMMEND_MYSQL_USER"],
        password=os.environ.get("RECOMMEND_MYSQL_PASSWORD", ""),
        database=os.environ.get("RECOMMEND_MYSQL_DATABASE", "music"),
        charset="utf8mb4",
        connect_timeout=10,
        read_timeout=15,
    )


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=KEYS)
    parser.add_argument("--top", type=integer_in(1, 100), default=30)
    parser.add_argument("--ttl-hours", type=integer_in(1, 720), default=48)
    parser.add_argument("--days", type=integer_in(1, 365), default=30, help="ItemCF playback window")
    parser.add_argument("--max-songs-per-user", type=integer_in(2, 100), default=40, help="ItemCF user profile limit")
    parser.add_argument("--min-support", type=integer_in(1, 100), default=2, help="ItemCF minimum shared listeners")
    parser.add_argument("--max-songs", type=integer_in(2, 5000), default=2000, help="Semantic catalog limit")
    parser.add_argument("--metadata", type=Path, help="Optional semantic mood and lyric summaries")
    parser.add_argument("--local-files-only", action="store_true", help="Disallow embedding model downloads")
    args = parser.parse_args()

    import redis

    with connect_mysql() as connection:
        neighbors = build_itemcf(connection, args) if args.mode == "itemcf" else build_semantic(connection, args)

    with redis.Redis(
        host=os.environ.get("RECOMMEND_REDIS_HOST", "127.0.0.1"),
        port=int(os.environ.get("RECOMMEND_REDIS_PORT", "6379")),
        db=int(os.environ.get("RECOMMEND_REDIS_DB", "0")),
        username=os.environ.get("RECOMMEND_REDIS_USER") or None,
        password=os.environ.get("RECOMMEND_REDIS_PASSWORD") or None,
        socket_connect_timeout=5,
        socket_timeout=15,
    ) as client:
        publish_snapshot(client, KEYS[args.mode], neighbors, ttl=args.ttl_hours * 3600)

    print(f"Updated {KEYS[args.mode]} with {len(neighbors)} songs")


if __name__ == "__main__":
    main()
