#!/usr/bin/env python3
"""Record the Wikimedia responses used as test fixtures, and the mapper's expected output for them.

Run from the repo root: `python3 tools/content/record_fixtures.py`. Needs the network; the tests never do.
Entities are trimmed to the properties the mapper reads. Feed fixtures keep the real structure with
placeholder text, because post and video text belongs to its authors.
"""
from __future__ import annotations

import json
import re
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import wikidata_map as wm  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "shared/src/androidHostTest/resources/fixtures"
UA = "FanDeckContentTools/0.1 (https://github.com/agent7jacob-7177/fandeck-android)"
WD = "https://www.wikidata.org/w/api.php"
ATHLETES = {"Q615": "soccer", "Q213854": "cricket", "Q36159": "basketball"}
PACK_NAMES = ["Lionel Messi", "Megan Rapinoe", "Sunil Chhetri"]
KEEP = {"P31", "P641", "P569", "P570", "P19", "P27", "P1532", "P413", "P2048", "P54", "P166", "P18",
        *wm.LINK_PROPS.values()}
YOUTUBE_CHANNEL = "UCWJ2lWNubArHWmf3FIHbfcQ"


def get(url: str, params: dict | None = None, raw: bool = False):
    if params:
        url += "?" + urllib.parse.urlencode(params)
    request = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(request, timeout=60) as response:
        body = response.read().decode("utf-8")
    time.sleep(0.5)
    return body if raw else json.loads(body)


def write(path: str, data) -> None:
    target = OUT / path
    target.parent.mkdir(parents=True, exist_ok=True)
    text = data if isinstance(data, str) else json.dumps(data, indent=1, ensure_ascii=False, sort_keys=True) + "\n"
    target.write_text(text, encoding="utf-8")


def entity(qid: str) -> dict:
    data = get(WD, {"action": "wbgetentities", "ids": qid, "props": "labels|descriptions|claims|sitelinks",
                    "languages": "en|mul", "sitefilter": "enwiki", "format": "json"})
    item = data["entities"][qid]
    item["claims"] = {p: v for p, v in item["claims"].items() if p in KEEP}
    for group in item["claims"].values():
        for statement in group:
            statement.pop("references", None)
    for key in ("pageid", "ns", "title", "lastrevid", "modified", "type"):
        item.pop(key, None)
    return {"entities": {qid: item}}


def labels(ids: list[str]) -> dict:
    merged: dict = {"entities": {}}
    for start in range(0, len(ids), 50):
        data = get(WD, {"action": "wbgetentities", "ids": "|".join(ids[start:start + 50]), "props": "labels",
                        "languages": "en|mul", "format": "json"})
        for qid, item in data["entities"].items():
            merged["entities"][qid] = {"id": qid, "labels": item.get("labels", {})}
    return merged


def search(term: str) -> dict:
    return get(WD, {"action": "query", "list": "search", "srlimit": 5, "format": "json",
                    "srsearch": f"{term} haswbstatement:P31=Q5 haswbstatement:P641"})


def imageinfo(file_name: str) -> dict:
    return get("https://commons.wikimedia.org/w/api.php",
               {"action": "query", "titles": "File:" + file_name, "prop": "imageinfo",
                "iiprop": "url|extmetadata", "iiurlwidth": 640, "format": "json",
                "iiextmetadatafilter": "Artist|LicenseShortName|LicenseUrl"})


def first_imageinfo(response: dict) -> dict | None:
    for page in response.get("query", {}).get("pages", {}).values():
        infos = page.get("imageinfo") or []
        if infos:
            return infos[0]
    return None


def record_athlete(qid: str, sports: list[dict]) -> dict:
    raw = entity(qid)
    item = raw["entities"][qid]
    write(f"wikidata/entity_{qid}.json", raw)
    label_response = labels(wm.referenced_ids(item))
    write(f"wikidata/labels_{qid}.json", label_response)
    label_map = {}
    for k, v in label_response["entities"].items():
        found = v.get("labels", {})
        val = (found.get("en") or found.get("mul") or {}).get("value")
        if val:
            label_map[k] = val
    intro = photo = None
    title = item.get("sitelinks", {}).get("enwiki", {}).get("title")
    if title:
        summary = get("https://en.wikipedia.org/api/rest_v1/page/summary/" + urllib.parse.quote(title.replace(" ", "_")))
        summary = {k: summary[k] for k in ("title", "extract", "content_urls") if k in summary}
        write(f"wikipedia/summary_{qid}.json", summary)
        intro = wm.intro_from_summary(summary)
    files = wm.statements(item, "P18")
    if files:
        info = imageinfo(files[0]["mainsnak"]["datavalue"]["value"])
        write(f"commons/imageinfo_{qid}.json", info)
        photo = wm.photo_from_imageinfo(first_imageinfo(info))
    athlete = wm.map_athlete(item, label_map, sports, intro=intro, photo=photo)
    write(f"expected/athlete_{qid}.json", athlete)
    return athlete


def record_feeds() -> None:
    xml = get("https://www.youtube.com/feeds/videos.xml", {"channel_id": YOUTUBE_CHANNEL}, raw=True)
    head, *entries = xml.split("<entry>")
    kept = []
    for number, entry in enumerate(entries[:3], 1):
        entry = re.sub(r"<title>.*?</title>", f"<title>Video title {number}</title>", entry, flags=re.S)
        entry = re.sub(r"<media:title>.*?</media:title>", f"<media:title>Video title {number}</media:title>", entry, flags=re.S)
        entry = re.sub(r"<media:description>.*?</media:description>", "<media:description>Description</media:description>", entry, flags=re.S)
        entry = entry.split("</entry>")[0] + "</entry>\n"
        kept.append(entry)
    head = re.sub(r"<title>.*?</title>", "<title>Channel title</title>", head, flags=re.S)
    head = re.sub(r"<name>.*?</name>", "<name>Channel name</name>", head, flags=re.S)
    kept = [re.sub(r"<name>.*?</name>", "<name>Channel name</name>", e, flags=re.S) for e in kept]
    write("feed/youtube_channel.xml", head + "<entry>" + "<entry>".join(kept) + "</feed>\n")


def main() -> None:
    sports = json.loads((ROOT / "content/v1/index.json").read_text())["sports"]
    for qid in ATHLETES:
        athlete = record_athlete(qid, sports)
        print(qid, athlete["name"], athlete["sport"], len(athlete["teams"]), "teams", "photo" in athlete)
    write("wikidata/search_kohli.json", search("kohli"))
    pack = []
    for name in PACK_NAMES:
        hit = search(name)["query"]["search"][0]["title"]
        athlete = record_athlete(hit, sports) if hit not in ATHLETES else json.loads((OUT / f"expected/athlete_{hit}.json").read_text())
        athlete = dict(athlete, reviewed=True)
        wikipedia = athlete["links"].get("wikipedia", athlete["sources"][0])
        athlete["facts"] = [{"text": f"Fixture fact {n} about {athlete['name']}.", "source_url": wikipedia} for n in (1, 2, 3)]
        athlete["review"] = {"status": "approved", "checked_by": "fixture", "approved_by": "fixture", "flags": []}
        pack.append(athlete)
        print("pack", hit, athlete["name"])
    write("soccer/pack.json", {"schema_version": 1, "pack_version": 1, "sport": "soccer",
                               "generated_at": "2026-12-01T00:00:00Z", "licence": "CC BY-SA 4.0", "athletes": pack})
    index = json.loads((ROOT / "content/v1/index.json").read_text())
    index["packs"] = [{"sport": "soccer", "pack_version": 1, "count": len(pack), "path": "soccer/pack.json"}]
    write("index.json", index)
    record_feeds()


if __name__ == "__main__":
    main()
