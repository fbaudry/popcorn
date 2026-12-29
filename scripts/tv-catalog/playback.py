"""Generate and serve the synthetic TV demo test pattern on macOS."""

import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import threading

_MIME_VIDEO = "video/mp4"
_MIME_PLAYLIST = "application/vnd.apple.mpegurl"
_MIME_SEGMENT = "video/iso.segment"
_ROUTES = {
    "/demo/video.mp4": ("video.mp4", _MIME_VIDEO),
    "/demo/playlist.m3u8": ("playlist.m3u8", _MIME_PLAYLIST),
    "/demo/init.mp4": ("init.mp4", _MIME_VIDEO),
}
_VOD = re.compile(r"/(?:movie|series)/[^/]+/[^/]+/[^/]+\.mp4")
_LIVE = re.compile(r"/live/[^/]+/[^/]+/[^/]+\.m3u8")
_SEGMENT = re.compile(r"/demo/segment-([0-9]{1,6})\.m4s")
_RANGE = re.compile(r"bytes=([0-9]{0,20})-([0-9]{0,20})", re.IGNORECASE)
_CHUNK_SIZE = 64 * 1024
_lock = threading.Lock()
_directory = None


def prepare_playback():
    """Warm the process-local media cache without delaying server startup."""
    global _directory
    with _lock:
        if _directory is not None:
            return
        _directory = tempfile.TemporaryDirectory(prefix="popcorn-playback-")
        threading.Thread(
            target=_generate, args=(Path(_directory.name),), daemon=True
        ).start()


def _generate(directory):
    script = Path(__file__).with_name("Playback.swift")
    try:
        subprocess.run(
            ["/usr/bin/swift", "-module-cache-path", str(directory / "modules"),
             str(script), str(directory)],
            check=True,
            stdin=subprocess.DEVNULL,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            timeout=120,
        )
    except (OSError, subprocess.SubprocessError):
        print("La préparation de la mire vidéo de démonstration a échoué.", file=sys.stderr)


def _asset(path):
    if path in _ROUTES:
        return _ROUTES[path]
    if _VOD.fullmatch(path):
        return _ROUTES["/demo/video.mp4"]
    if _LIVE.fullmatch(path):
        return _ROUTES["/demo/playlist.m3u8"]
    segment = _SEGMENT.fullmatch(path)
    if segment:
        return f"segment-{int(segment[1])}.m4s", _MIME_SEGMENT
    return None


def _byte_range(header, size):
    match = _RANGE.fullmatch(header)
    if not match or size == 0:
        return None
    first, last = match.groups()
    if first:
        start = int(first)
        end = min(int(last), size - 1) if last else size - 1
        return (start, end) if start <= end else None
    if last and int(last) > 0:
        return max(size - int(last), 0), size - 1
    return None


def _empty(handler, status, **headers):
    handler.send_response(status)
    handler.send_header("Content-Length", "0")
    handler.send_header("Cache-Control", "no-store")
    for name, value in headers.items():
        handler.send_header(name, value)
    handler.end_headers()


def serve_playback(handler, path):
    """Serve a matched playback route and report whether it was handled."""
    asset = _asset(path)
    if asset is None:
        return False

    name, mime = asset
    if _directory is None:
        _empty(handler, 503, **{"Retry-After": "1"})
        return True

    directory = Path(_directory.name)
    if mime == _MIME_SEGMENT or name == "init.mp4":
        if not (directory / "playlist.m3u8").is_file():
            _empty(handler, 503, **{"Retry-After": "1"})
            return True

    try:
        with (directory / name).open("rb") as stream:
            _serve_file(handler, stream, mime)
    except FileNotFoundError:
        if mime == _MIME_SEGMENT or name == "init.mp4":
            _empty(handler, 404)
        else:
            _empty(handler, 503, **{"Retry-After": "1"})
    except (BrokenPipeError, ConnectionResetError):
        return True
    return True


def _serve_file(handler, stream, mime):
    size = os.fstat(stream.fileno()).st_size
    range_header = handler.headers.get("Range")
    if range_header is None:
        status = 200
        start, end = 0, size - 1
    else:
        selected = _byte_range(range_header, size)
        if selected is None:
            _empty(handler, 416, **{"Content-Range": f"bytes */{size}", "Accept-Ranges": "bytes"})
            return
        status = 206
        start, end = selected

    remaining = end - start + 1
    handler.send_response(status)
    handler.send_header("Content-Type", mime)
    handler.send_header("Content-Length", str(remaining))
    handler.send_header("Accept-Ranges", "bytes")
    handler.send_header("Cache-Control", "no-store")
    if status == 206:
        handler.send_header("Content-Range", f"bytes {start}-{end}/{size}")
    handler.end_headers()
    if handler.command == "HEAD":
        return
    stream.seek(start)
    while remaining > 0:
        data = stream.read(min(_CHUNK_SIZE, remaining))
        if not data:
            break
        handler.wfile.write(data)
        remaining -= len(data)
