"""Generate deterministic TV demo artwork as JPEG, entirely on the local Mac."""

import atexit
from functools import lru_cache
import json
from pathlib import Path
from queue import Queue
import struct
import subprocess
from tempfile import TemporaryDirectory
from threading import Lock


MIME = "image/jpeg"
_KINDS = {"logo", "poster", "wide"}
_SOURCE = Path(__file__).with_name("Artwork.swift").resolve()
_BUILD_LOCK = Lock()
_BUILD = None


def _executable():
    global _BUILD
    with _BUILD_LOCK:
        if _BUILD is None:
            build = TemporaryDirectory(prefix="popcorn-artwork-")
            output = Path(build.name) / "artwork"
            try:
                subprocess.run(
                    ["/usr/bin/swiftc", "-O", "-module-cache-path", build.name,
                     str(_SOURCE), "-o", str(output)],
                    check=True, timeout=120, stdin=subprocess.DEVNULL,
                )
            except BaseException:
                build.cleanup()
                raise
            _BUILD = build
        return Path(_BUILD.name) / "artwork"


class _Worker:
    def __init__(self):
        self.process = None

    def close(self):
        if self.process is not None:
            self.process.kill()
            self.process.communicate()
            self.process = None

    def render(self, request):
        for attempt in range(2):
            if self.process is None:
                self.process = subprocess.Popen(
                    [_executable()], stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                )

            try:
                self.process.stdin.write(request + b"\n")
                self.process.stdin.flush()
                header = self.process.stdout.read(4)
                size = struct.unpack(">I", header)[0] if len(header) == 4 else 0
                image = self.process.stdout.read(size) if size else b""
                if len(image) == size and image.startswith(b"\xff\xd8"):
                    return image
            except BrokenPipeError:
                pass

            self.close()
        raise RuntimeError("Échec du rendu de l’illustration synthétique")


_WORKERS = (_Worker(), _Worker())
_AVAILABLE = Queue()
for _worker in _WORKERS:
    _AVAILABLE.put(_worker)


@atexit.register
def _close():
    for worker in _WORKERS:
        worker.close()
    if _BUILD is not None:
        _BUILD.cleanup()


@lru_cache(maxsize=256)
def render(kind: str, item_id: int, title: str, genre: str) -> bytes:
    """Return one square logo, 2:3 poster or text-free 16:9 backdrop."""
    if kind not in _KINDS:
        raise ValueError(f"Format d’illustration inconnu : {kind}")
    request = json.dumps(
        {"kind": kind, "itemID": item_id, "title": title, "genre": genre},
        ensure_ascii=False,
    ).encode("utf-8")
    worker = _AVAILABLE.get()
    try:
        return worker.render(request)
    finally:
        _AVAILABLE.put(worker)
