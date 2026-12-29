"""Exercise the public catalog and artwork routes over HTTP on loopback."""

from http.client import HTTPConnection
from http.server import ThreadingHTTPServer
import json
from threading import Thread
import unittest
from urllib.parse import urlsplit

from server import Handler, HOST


class ServerTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        server = ThreadingHTTPServer((HOST, 0), Handler)
        cls.addClassCleanup(server.server_close)
        worker = Thread(target=server.serve_forever, kwargs={"poll_interval": 0.01})
        worker.start()
        cls.addClassCleanup(worker.join)
        cls.addClassCleanup(server.shutdown)
        cls.port = server.server_port

    def request(self, path, method="GET"):
        connection = HTTPConnection(HOST, self.port, timeout=30)
        try:
            connection.request(method, path)
            response = connection.getresponse()
            return response.status, response.headers, response.read()
        finally:
            connection.close()

    def api(self, query=""):
        status, headers, body = self.request("/player_api.php" + query)
        self.assertEqual(status, 200)
        self.assertEqual(headers["Content-Type"], "application/json; charset=utf-8")
        self.assertEqual(headers["Cache-Control"], "no-store")
        self.assertEqual(int(headers["Content-Length"]), len(body))
        return json.loads(body)

    def test_api_authentication_and_filtering(self):
        session = self.api("?username=demo&password=demo")
        self.assertEqual(session["user_info"]["auth"], 1)
        categories = self.api("?action=get_live_categories")
        self.assertEqual(len(categories), 12)
        category_id = categories[0]["category_id"]
        channels = self.api(f"?action=get_live_streams&category_id={category_id}")
        self.assertEqual(len(channels), 20)
        self.assertTrue(all(channel["category_id"] == category_id for channel in channels))

    def test_serves_generated_jpeg_from_api_url(self):
        film = self.api("?action=get_vod_info&vod_id=20000")["info"]
        for url in (film["movie_image"], film["backdrop_path"][0]):
            with self.subTest(url=url):
                image_url = urlsplit(url)
                self.assertEqual(image_url.netloc, "10.0.2.2:38914")
                status, headers, image = self.request(image_url.path)
                self.assertEqual(status, 200)
                self.assertEqual(headers["Content-Type"], "image/jpeg")
                self.assertEqual(int(headers["Content-Length"]), len(image))
                self.assertTrue(image.startswith(b"\xff\xd8") and image.endswith(b"\xff\xd9"))

    def test_unknown_routes_and_artwork(self):
        for path in ("/", "/frame", "/art/v1/poster/10001.jpg"):
            with self.subTest(path=path):
                self.assertEqual(self.request(path)[0], 404)
        self.assertEqual(self.request("/frame", method="HEAD")[0], 404)


if __name__ == "__main__":
    unittest.main()
