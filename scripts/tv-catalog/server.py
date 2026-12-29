"""Serve the Popcorn TV demo catalog on the Mac loopback interface."""

from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import re
import subprocess
from urllib.parse import parse_qs, urlsplit

from artwork import MIME, render
from catalog import Catalog
from playback import prepare_playback, serve_playback


HOST = "127.0.0.1"
PORT = 38914
CATALOG = Catalog()
_ART_PATH = re.compile(r"/art/v1/(logo|poster|wide)/([0-9]{1,9})\.jpg")


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *_):
        pass  # Xtream requests can carry credentials in the query or path.

    def reply(self, body, mime, cache="no-store"):
        self.send_response(200)
        self.send_header("Content-Type", mime)
        self.send_header("Cache-Control", cache)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        try:
            self.wfile.write(body)
        except (BrokenPipeError, ConnectionResetError):
            pass

    def do_GET(self):
        url = urlsplit(self.path)
        if url.path == "/player_api.php":
            params = {name: values[0] for name, values in parse_qs(url.query).items()}
            body = json.dumps(CATALOG.query(params), ensure_ascii=False, separators=(",", ":"))
            return self.reply(body.encode("utf-8"), "application/json; charset=utf-8")

        match = _ART_PATH.fullmatch(url.path)
        if match:
            kind, number = match.groups()
            item_id = int(number)
            art = CATALOG.art(kind, item_id)
            if art:
                try:
                    image = render(kind, item_id, *art)
                except (OSError, RuntimeError, subprocess.SubprocessError):
                    return self.send_error(503)
                return self.reply(image, MIME, "private, max-age=86400")

        if not serve_playback(self, url.path):
            self.send_error(404)

    def do_HEAD(self):
        if not serve_playback(self, urlsplit(self.path).path):
            self.send_error(404)


def main():
    with ThreadingHTTPServer((HOST, PORT), Handler) as server:
        print("Préparation du catalogue de démonstration…", flush=True)
        prepare_playback()
        try:
            render("logo", 10001, *CATALOG.artwork[10001])
        except (OSError, RuntimeError, subprocess.SubprocessError) as error:
            raise SystemExit(f"Échec du rendu Swift : {error}") from error
        print(f"Catalogue Popcorn sur http://{HOST}:{PORT} · Ctrl+C pour arrêter", flush=True)
        server.serve_forever()


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        pass
