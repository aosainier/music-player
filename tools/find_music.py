"""批量搜索并保存 Openverse 标记为 CC0 的 Freesound 音频预览。"""

import argparse
import hashlib
import json
import re
import sys
import tempfile
from pathlib import Path
from urllib.error import HTTPError
from urllib.parse import urlencode, urlsplit
from urllib.request import Request, urlopen


AGENT = "MusicPlayerDiscovery/1.0 (https://github.com/aosainier/music-player)"
LICENSE = "https://creativecommons.org/publicdomain/zero/1.0/"


def fetch(url):
    return urlopen(Request(url, headers={"User-Agent": AGENT}), timeout=25)


def search(query, page):
    params = urlencode(dict(q=query, license="cc0", length="medium", page_size=10,
                            page=page, source="freesound"))
    with fetch("https://api.openverse.org/v1/audio/?" + params) as response:
        return json.load(response)


def eligible(item):
    url = urlsplit(item.get("url") or "")
    return (
        item.get("license") == "cc0"
        and item.get("license_url") == LICENSE
        and not item.get("mature")
        and item.get("category") in (None, "", "music")
        and (item.get("duration") or 0) >= 60_000
        and url.scheme == "https"
        and url.netloc == "cdn.freesound.org"
        and url.path.startswith("/previews/")
        and url.path.endswith(".mp3")
        and item.get("foreign_landing_url")
        and item.get("id")
    )


def save(item, folder):
    name = f"{item.get('creator') or 'Unknown'} - {item.get('title') or 'Untitled'}"
    name = re.sub(r'[<>:"/\\|?*\x00-\x1f]', "_", name)[:95].strip(" .")
    name = re.sub(r"\.(mp3|wav|flac|ogg)$", "", name, flags=re.I)
    with tempfile.NamedTemporaryFile(dir=folder, suffix=".part", delete=False) as output:
        temp = Path(output.name)
    try:
        digest = hashlib.sha256()
        with fetch(item["url"]) as audio, temp.open("wb") as stream:
            if urlsplit(audio.url).netloc != "cdn.freesound.org":
                raise ValueError("预览地址发生跨站跳转")
            while block := audio.read(65536):
                if stream.tell() + len(block) > 50 * 1024 * 1024:
                    raise ValueError("音频超过 50 MB")
                stream.write(block)
                digest.update(block)
            expected = audio.headers.get("Content-Length")
            if expected and stream.tell() != int(expected):
                raise ValueError("下载不完整")
        with temp.open("rb") as stream:
            head = stream.read(3)
        if not (head == b"ID3" or (len(head) >= 2 and head[0] == 255 and head[1] & 224 == 224)):
            raise ValueError("响应不是 MP3 音频")
        suffix = digest.hexdigest()[:16]
        existing = next(folder.glob(f"*-{suffix}.mp3"), None)
        if existing:
            return existing, False
        target = folder / f"{name}-{suffix}.mp3"
        temp.replace(target)
        return target, True
    finally:
        temp.unlink(missing_ok=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("queries", nargs="*", help="关键词或曲名，每个短语用引号括起")
    parser.add_argument("--list", type=Path, help="UTF-8 清单，每行一个搜索词")
    parser.add_argument("--out", type=Path, default=Path.home() / "Music" / "TalkTracks")
    parser.add_argument("--limit", type=int, default=3, help="每个搜索词最多保存的条数")
    parser.add_argument("--dry-run", action="store_true", help="仅列出候选")
    args = parser.parse_args()
    queries = args.queries
    if args.list:
        queries.extend(args.list.read_text(encoding="utf-8-sig").splitlines())
    queries = list(dict.fromkeys(q.strip() for q in queries if q.strip()))
    if not queries or not 1 <= args.limit <= 30:
        parser.error("请提供搜索词或清单，每词数量为 1 到 30")
    manifest = args.out / "sources.jsonl"
    seen = set()
    if not args.dry_run:
        args.out.mkdir(parents=True, exist_ok=True)
        if manifest.exists():
            for line in manifest.read_text(encoding="utf-8").splitlines():
                record = json.loads(line)
                if (args.out / record["file"]).is_file():
                    seen.add(record["id"])
    saved = errors = 0
    for query in queries:
        count = 0
        for page in range(1, 11):
            try:
                results = search(query, page)
            except (OSError, ValueError) as exc:
                print(f"{query} 搜索失败：{exc}", file=sys.stderr)
                errors += 1
                if isinstance(exc, HTTPError) and exc.code == 429:
                    return 1
                break
            for item in results["results"]:
                if not eligible(item) or item["id"] in seen:
                    continue
                if args.dry_run:
                    print(query, item["title"], item["duration"] // 1000, "秒", item["foreign_landing_url"])
                else:
                    try:
                        path, created = save(item, args.out)
                    except (OSError, ValueError) as exc:
                        print(f"{item['title']} 下载失败：{exc}", file=sys.stderr)
                        errors += 1
                        continue
                    record = {key: item.get(key) for key in (
                        "id", "title", "creator", "license", "license_url", "foreign_landing_url", "url"
                    )}
                    record.update(file=path.name, query=query, preview=True)
                    with manifest.open("a", encoding="utf-8") as stream:
                        stream.write(json.dumps(record, ensure_ascii=False) + "\n")
                    if not created:
                        seen.add(item["id"])
                        continue
                    print("已保存", path)
                    saved += 1
                seen.add(item["id"])
                count += 1
                if count == args.limit:
                    break
            if count == args.limit or page >= results.get("page_count", 1):
                break
        if not count:
            print(f"{query} 没有符合条件的新结果")
    if not args.dry_run:
        print(f"新增 {saved} 首，目录 {args.out}")
    return int(errors > 0)


if __name__ == "__main__":
    raise SystemExit(main())
