"""HTTP contract tests for the TV demo playback routes."""

from http.client import HTTPConnection
from http.server import ThreadingHTTPServer
from pathlib import Path
import tempfile
import threading
import unittest
from unittest.mock import patch

import playback

from server import Handler


class PlaybackTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        cache = patch.object(playback, "_directory", directory)
        cache.start()
        self.addCleanup(cache.stop)

        self.video = b"0123456789" * 8000
        self.playlist = b'#EXTM3U\n#EXT-X-MAP:URI="/demo/init.mp4"\n/demo/segment-0.m4s\n'
        (self.root / "video.mp4").write_bytes(self.video)
        (self.root / "playlist.m3u8").write_bytes(self.playlist)
        (self.root / "init.mp4").write_bytes(b"init")
        (self.root / "segment-0.m4s").write_bytes(b"fragment")
        (self.root / "local-only.txt").write_bytes(b"private")

        self.server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        self.addCleanup(self.server.server_close)
        self.worker = threading.Thread(target=self.server.serve_forever, kwargs={"poll_interval": 0.01})
        self.worker.start()
        self.addCleanup(self.worker.join)
        self.addCleanup(self.server.shutdown)

    def request(self, path, *, method="GET", headers=None):
        connection = HTTPConnection("127.0.0.1", self.server.server_port, timeout=3)
        try:
            connection.request(method, path, headers=headers or {})
            response = connection.getresponse()
            return response.status, response.headers, response.read()
        finally:
            connection.close()

    def test_vod_access_and_head(self):
        for path in ("/movie/local/test/12.mp4", "/series/local/test/1002.mp4", "/demo/video.mp4"):
            with self.subTest(path=path):
                status, headers, body = self.request(path)
                self.assertEqual(status, 200)
                self.assertEqual(headers["Content-Type"], "video/mp4")
                self.assertEqual(headers["Accept-Ranges"], "bytes")
                self.assertEqual(int(headers["Content-Length"]), len(self.video))
                self.assertEqual(body, self.video)

        status, headers, body = self.request("/demo/video.mp4", method="HEAD")
        self.assertEqual(status, 200)
        self.assertEqual(int(headers["Content-Length"]), len(self.video))
        self.assertEqual(body, b"")

    def test_ranges(self):
        size = len(self.video)
        for header, start, end in (
            ("bytes=4-9", 4, 9),
            ("bytes=70004-", 70004, size - 1),
            ("bytes=-5", size - 5, size - 1),
            ("bytes=79999-90000", size - 1, size - 1),
        ):
            with self.subTest(header=header):
                status, headers, body = self.request("/demo/video.mp4", headers={"Range": header})
                self.assertEqual(status, 206)
                self.assertEqual(headers["Content-Range"], f"bytes {start}-{end}/{size}")
                self.assertEqual(int(headers["Content-Length"]), end - start + 1)
                self.assertEqual(body, self.video[start:end + 1])

    def test_unsatisfiable_ranges(self):
        for header in ("bytes=80000-", "bytes=-0", "bytes=-", "bytes=6-5", "bytes=1-2,4-5"):
            with self.subTest(header=header):
                status, headers, body = self.request("/demo/video.mp4", headers={"Range": header})
                self.assertEqual(status, 416)
                self.assertEqual(headers["Content-Range"], f"bytes */{len(self.video)}")
                self.assertEqual(body, b"")

    def test_hls_assets(self):
        for path, mime, content in (
            ("/live/local/test/51.m3u8", "application/vnd.apple.mpegurl", self.playlist),
            ("/demo/playlist.m3u8", "application/vnd.apple.mpegurl", self.playlist),
            ("/demo/init.mp4", "video/mp4", b"init"),
            ("/demo/segment-0.m4s", "video/iso.segment", b"fragment"),
        ):
            with self.subTest(path=path):
                status, headers, body = self.request(path)
                self.assertEqual(status, 200)
                self.assertEqual(headers["Content-Type"], mime)
                self.assertEqual(body, content)

    def test_only_known_asset_routes_are_served(self):
        for path in (
            "/demo/local-only.txt", "/demo/../local-only.txt", "/demo/%2E%2E/local-only.txt",
            "/demo/segment-9999.m4s", "/series/local/test/1002.mkv", "/frame",
        ):
            with self.subTest(path=path):
                status, _, body = self.request(path)
                self.assertEqual(status, 404)
                self.assertNotIn(b"private", body)

    def test_pending_generation(self):
        (self.root / "video.mp4").unlink()
        (self.root / "playlist.m3u8").unlink()
        for path in ("/demo/video.mp4", "/demo/playlist.m3u8", "/demo/init.mp4", "/demo/segment-0.m4s"):
            with self.subTest(path=path):
                status, headers, body = self.request(path)
                self.assertEqual(status, 503)
                self.assertEqual(headers["Retry-After"], "1")
                self.assertEqual(body, b"")


if __name__ == "__main__":
    unittest.main()
