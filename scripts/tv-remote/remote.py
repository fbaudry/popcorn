#!/usr/bin/env python3
"""View and control an already running Android TV emulator from localhost."""

import argparse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import os
from pathlib import Path
import re
import shutil
import subprocess
import threading

HOST = "127.0.0.1"
PORT = 38915
AUTHORITY = f"{HOST}:{PORT}"
ORIGIN = f"http://{AUTHORITY}"
INDEX = Path(__file__).with_name("index.html").read_bytes()
PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"
KEYS = {
    "up": "DPAD_UP",
    "down": "DPAD_DOWN",
    "left": "DPAD_LEFT",
    "right": "DPAD_RIGHT",
    "ok": "DPAD_CENTER",
    "back": "BACK",
    "play": "MEDIA_PLAY_PAUSE",
}


def find_adb():
    adb = shutil.which("adb")
    if adb:
        return adb
    executable = "adb.exe" if os.name == "nt" else "adb"
    for variable in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        if sdk := os.environ.get(variable):
            adb = shutil.which(str(Path(sdk) / "platform-tools" / executable))
            if adb:
                return adb
    return None


def emulator_serial(serial):
    match = re.fullmatch(r"emulator-([1-9][0-9]{0,4})", serial)
    if not match or int(match[1]) > 65535:
        raise argparse.ArgumentTypeError("utiliser un identifiant emulator-<port> fourni par adb devices")
    return serial


def avd_name(name):
    if not name.strip() or "\n" in name or "\r" in name:
        raise argparse.ArgumentTypeError("indiquer le nom exact de l’AVD actif")
    return name


class Remote:
    def __init__(self, adb, serial, avd):
        self.target = (adb, "-s", emulator_serial(serial))
        self.avd = avd_name(avd).encode("utf-8")
        self.capture = threading.Lock()
        self.control = threading.Lock()

    def adb(self, *args, timeout):
        return subprocess.check_output(
            [*self.target, *args], timeout=timeout, stderr=subprocess.DEVNULL
        )

    def matches_avd(self, timeout=1):
        try:
            name = self.adb("emu", "avd", "name", timeout=timeout)
            return name.splitlines()[:1] == [self.avd]
        except (OSError, subprocess.SubprocessError):
            return False


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *_):
        pass

    def reply(self, body, mime):
        self.send_response(200)
        self.send_header("Content-Type", mime)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Security-Policy", "default-src 'self'; frame-ancestors 'none'; "
                         "base-uri 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src blob:")
        self.end_headers()
        try:
            self.wfile.write(body)
        except (BrokenPipeError, ConnectionResetError):
            pass

    def do_GET(self):
        if (self.headers.get_all("Host") != [AUTHORITY]
                or self.headers.get_all("Origin", []) not in ([], [ORIGIN])
                or self.headers.get("Sec-Fetch-Site") not in (None, "none", "same-origin")):
            return self.send_error(403)
        if self.path == "/":
            return self.reply(INDEX, "text/html; charset=utf-8")
        if self.path != "/frame":
            return self.send_error(404)
        remote = self.server.remote
        with remote.capture:
            try:
                if not remote.matches_avd():
                    return self.send_error(503)
                image = remote.adb("exec-out", "screencap", "-p", timeout=4)
            except (OSError, subprocess.SubprocessError):
                return self.send_error(503)
        if not image.startswith(PNG_SIGNATURE):
            return self.send_error(503)
        self.reply(image, "image/png")

    def do_POST(self):
        if self.path != "/key":
            return self.send_error(404)
        if (self.headers.get_all("Host") != [AUTHORITY]
                or self.headers.get_all("Origin") != [ORIGIN]
                or self.headers.get("Sec-Fetch-Site", "same-origin") != "same-origin"):
            return self.send_error(403)
        key = KEYS.get(self.headers.get("X-Popcorn-Key"))
        if (not key or self.headers.get_all("Content-Length", []) not in ([], ["0"])
                or "Transfer-Encoding" in self.headers):
            return self.send_error(400)
        remote = self.server.remote
        if not remote.control.acquire(blocking=False):
            return self.send_error(429)
        try:
            if not remote.matches_avd():
                return self.send_error(503)
            remote.adb("shell", "input", "keyevent", key, timeout=2)
        except (OSError, subprocess.SubprocessError):
            return self.send_error(503)
        finally:
            remote.control.release()
        self.send_response(204)
        self.end_headers()


def main():
    parser = argparse.ArgumentParser(description="Afficher et piloter un émulateur Android TV déjà lancé.")
    parser.add_argument("--serial", required=True, type=emulator_serial, help="identifiant fourni par adb devices")
    parser.add_argument("--avd", required=True, type=avd_name, help="nom exact de l’AVD actif")
    args = parser.parse_args()
    adb = find_adb()
    if not adb:
        raise SystemExit("ADB introuvable. Ajouter platform-tools au PATH ou définir ANDROID_HOME.")
    remote = Remote(adb, args.serial, args.avd)
    if not remote.matches_avd(timeout=5):
        raise SystemExit("Émulateur introuvable ou nom d’AVD différent. Vérifier --serial et --avd.")
    try:
        server = ThreadingHTTPServer((HOST, PORT), Handler)
    except OSError:
        raise SystemExit(f"Impossible d’écouter sur {ORIGIN}/. Vérifier si le port est déjà utilisé.") from None
    with server:
        server.remote = remote
        print(f"Android TV · {ORIGIN}/ · Ctrl+C pour fermer", flush=True)
        server.serve_forever()


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        pass
