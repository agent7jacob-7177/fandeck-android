#!/usr/bin/env python3
"""Fill `photo.focus` (docs/DATA_FORMAT.md, Photo) of athletes by finding the face in their photo.

Usage:
    python3 tools/content/photo_focus.py cricket [--dir DIR] [--qid Q1 Q2 ...] [--dry-run]

Reads content/athletes/<sport>/*.json (or DIR/*.json), downloads each photo.url, looks for faces and
writes focus {x, y}: the centre of the face as a fraction (0-1) of the picture's width and height.

* A focus that is already set is never overwritten: a hand-set one in content/photos/chosen.json
  (which fetch.py copies to photo.focus) always wins, and so does any focus already in the file.
* With several faces the one clearly in front (3 times the size of the next) counts. With no face, or a
  group, focus is left out and the athlete is printed under CHECK BY HAND.
* Soccer photos get no focus: --sport soccer is refused.

This is a maintainer tool. The face detector (OpenCV, `pip install opencv-python-headless numpy`) is imported
only when the command runs; it is not an app or CI dependency. Tests pass a stub detector.
Exit code: 0 = done, 1 = error (bad sport, detector missing).
"""
from __future__ import annotations

import argparse
import hashlib
import json
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path
from typing import Callable

sys.path.insert(0, str(Path(__file__).parent))

ROOT = Path(__file__).resolve().parents[2]
ATHLETES = ROOT / "content" / "athletes"
MODEL_URL = ("https://media.githubusercontent.com/media/opencv/opencv_zoo/main/models/"
             "face_detection_yunet/face_detection_yunet_2023mar.onnx")
MODEL_SHA256 = "8f2383e4dd3cfbb4553ea8718107fc0423210dc964f9f4280604804ed2552fa4"
MIN_SCORE = 0.7
MAIN_FACE = 3  # the main face is at least this many times as large as the next one
SPORTS = ("cricket", "basketball", "tennis", "baseball", "american_football")

# A detector takes the picture's bytes and returns (width, height, faces); a face is (x, y, w, h) in pixels.
Detector = Callable[[bytes], "tuple[int, int, list[tuple[int, int, int, int]]]"]
Download = Callable[[str], bytes]


class DetectorMissing(RuntimeError):
    pass


def model_file() -> Path:
    """OpenCV's YuNet face model (MIT, 230 KB), downloaded once to content/.cache and checked by its hash."""
    path = ROOT / "content" / ".cache" / "models" / MODEL_URL.rsplit("/", 1)[1]
    if not path.exists():
        data = download(MODEL_URL)
        if hashlib.sha256(data).hexdigest() != MODEL_SHA256:
            raise DetectorMissing("the face model download is not the expected file")
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
    return path


def load_detector() -> Detector:
    """The OpenCV YuNet face detector, imported now and not before."""
    try:
        import cv2
        import numpy as np
    except ImportError as exc:
        raise DetectorMissing(
            "photo_focus.py needs OpenCV to find faces and it is not installed. "
            "Install it for this run only: pip install opencv-python-headless numpy"
        ) from exc
    net = cv2.FaceDetectorYN.create(str(model_file()), "", (320, 320), MIN_SCORE)

    def detect(data: bytes):
        image = cv2.imdecode(np.frombuffer(data, np.uint8), cv2.IMREAD_COLOR)
        if image is None:
            raise ValueError("not a picture")
        height, width = image.shape[:2]
        net.setInputSize((width, height))
        _, found = net.detect(image)
        return width, height, [tuple(int(v) for v in face[:4]) for face in (found if found is not None else [])]

    return detect


def download(url: str) -> bytes:
    from fetch import UA

    # Wikimedia refuses quick downloads in a row (429): one at a time, with a pause, and wait when told to.
    for wait in (1, 10, 30, 60):
        time.sleep(wait)
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": UA}), timeout=120) as resp:
                return resp.read()
        except urllib.error.HTTPError as error:
            if error.code != 429:
                raise
    raise RuntimeError("Wikimedia keeps refusing the download (429)")


def focus_of(width: int, height: int, faces: list) -> dict | None:
    """The centre of the one face, or of the one clearly in front of the others; None for no face or a group."""
    if not faces or width <= 0 or height <= 0:
        return None
    first, *others = sorted(faces, key=lambda f: f[2] * f[3], reverse=True)
    if others and first[2] * first[3] < MAIN_FACE * others[0][2] * others[0][3]:
        return None
    x, y, w, h = first
    return {"x": round(min(max((x + w / 2) / width, 0.0), 1.0), 3), "y": round(min(max((y + h / 2) / height, 0.0), 1.0), 3)}


def run(
    sport: str,
    folder: Path,
    detector: Detector,
    fetch_bytes: Download = download,
    qids: list[str] | None = None,
    dry_run: bool = False,
) -> tuple[list[str], list[str]]:
    """Returns (filled, to_check): the qids that got a focus and the ones left for a manual check."""
    if sport == "soccer":
        raise ValueError("soccer photos get no focus")
    if sport not in SPORTS:
        raise ValueError(f"unknown sport '{sport}' (one of: {', '.join(SPORTS)})")
    filled: list[str] = []
    check: list[str] = []
    for path in sorted(folder.glob("*.json")):
        athlete = json.loads(path.read_text(encoding="utf-8"))
        qid = athlete.get("id", path.stem)
        photo = athlete.get("photo")
        if (qids and qid not in qids) or not isinstance(photo, dict) or "focus" in photo:
            continue
        try:
            width, height, faces = detector(fetch_bytes(photo["url"]))
        except Exception as exc:  # one bad download must not stop the run
            check.append(f"{qid} {athlete.get('name', '')}: {exc}")
            continue
        focus = focus_of(width, height, faces)
        if focus is None:
            check.append(f"{qid} {athlete.get('name', '')}: {'no face' if not faces else f'{len(faces)} faces'}")
            continue
        photo["focus"] = focus
        filled.append(qid)
        if not dry_run:
            path.write_text(json.dumps(athlete, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return filled, check


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("sport")
    parser.add_argument("--dir", type=Path, help="athlete files to read (default content/athletes/<sport>)")
    parser.add_argument("--qid", nargs="*", help="only these athletes")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args(argv)
    if args.sport == "soccer" or args.sport not in SPORTS:
        print(f"error: {'soccer photos get no focus' if args.sport == 'soccer' else 'unknown sport ' + args.sport}", file=sys.stderr)
        return 1
    try:
        detector = load_detector()
    except DetectorMissing as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    filled, check = run(args.sport, args.dir or ATHLETES / args.sport, detector, qids=args.qid, dry_run=args.dry_run)
    print(f"focus set for {len(filled)} athletes")
    if check:
        print("CHECK BY HAND (focus left out):")
        for line in check:
            print(f"  {line}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
