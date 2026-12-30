#!/usr/bin/env python3
"""View and control an already running Android TV emulator from localhost."""

import argparse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import os
from pathlib import Path
import re
import secrets
import select
import shutil
import subprocess
import threading
from time import monotonic

HOST = "127.0.0.1"
PORT = 38915
INDEX = Path(__file__).with_name("index.html").read_bytes()
PLAYER = Path(__file__).with_name("player.mjs").read_bytes()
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


def port_number(value):
    if not re.fullmatch(r"[0-9]{1,5}", value) or not 1 <= int(value) <= 65535:
        raise argparse.ArgumentTypeError("indiquer un port entre 1 et 65535")
    return int(value)


class Remote:
    def __init__(self, adb, serial, avd, port=PORT, real=None):
        self.target = (adb, "-s", emulator_serial(serial))
        self.avd = avd_name(avd).encode("utf-8")
        self.authority = f"{HOST}:{port}"
        self.origin = f"http://{self.authority}"
        self.stats = (None, "waiting", 0, 0)
        self.capture = threading.Lock()
        self.control = threading.Lock()
        self.real = real
        self.gate = threading.Lock()
        self.view = None
        self.mode = "demo"
        self.recording = None

    def select(self, mode):
        # Called under gate. A fresh capability on every transition prevents
        # a delayed request (even from the same page) reaching another AVD.
        self.view = secrets.token_urlsafe(24)
        self.mode = mode
        self.stats = (None, "private" if mode == "private" else "waiting", 0, 0)
        if self.recording is not None:
            self.recording.kill()
        return self.view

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

    def begin(self, mime, size=None):
        self.send_response(200)
        self.send_header("Content-Type", mime)
        if size is not None:
            self.send_header("Content-Length", str(size))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Cross-Origin-Resource-Policy", "same-origin")
        self.send_header("Content-Security-Policy", "default-src 'self'; frame-ancestors 'none'; "
                         "base-uri 'none'; style-src 'unsafe-inline'; img-src blob:")
        self.end_headers()

    def reply(self, body, mime):
        self.begin(mime, len(body))
        try:
            self.wfile.write(body)
        except (BrokenPipeError, ConnectionResetError):
            pass

    def authorized(self):
        remote = self.server.remote
        tokens = self.headers.get_all("X-Popcorn-View", [])
        if remote.real is None:
            return not tokens
        return remote.view is not None and tokens == [remote.view]

    def device(self):
        remote = self.server.remote
        if not self.authorized() or remote.mode == "private":
            return None
        return remote if remote.mode == "demo" else remote.real

    def select_view(self, remote):
        modes = self.headers.get_all("X-Popcorn-Mode", [])
        with remote.gate:
            if remote.real is None or not self.authorized():
                return self.send_error(403)
            allowed = {"demo": ("private",), "private": ("demo", "real"), "real": ("demo", "private")}
            if len(modes) != 1 or modes[0] not in allowed[remote.mode]:
                return self.send_error(403)
            if modes[0] == "real" and not remote.real.matches_avd():
                return self.send_error(503)
            view = remote.select(modes[0])
        self.reply(view.encode(), "text/plain")

    def stream(self, device):
        remote = self.server.remote
        try:
            with remote.gate:
                if self.device() is not device:
                    return self.send_error(403)
                process = subprocess.Popen(
                    [*device.target, "exec-out", "screenrecord", "--output-format=h264",
                     "--bit-rate", "5000000", "--time-limit", "180", "-"],
                    stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, bufsize=0,
                )
                remote.recording = process
        except OSError:
            return self.send_error(503)
        # A static screen may stop producing bytes. Reap adb even if the viewer
        # disappears while read() is blocked. Socket select also works on Windows.
        done = threading.Event()
        deadline = monotonic() + 185
        last_data = monotonic()

        def watch():
            while not done.wait(0.5):
                if (monotonic() > min(deadline, last_data + 10)
                        or select.select([self.connection], [], [], 0)[0]):
                    process.kill()
                    break

        try:
            self.connection.settimeout(2)
            threading.Thread(target=watch, daemon=True).start()
            self.begin("video/h264")
            while data := process.stdout.read(65536):
                last_data = monotonic()
                with remote.gate:
                    if self.device() is not device:
                        break
                    self.wfile.write(data)
        except OSError:
            pass
        finally:
            done.set()
            with remote.gate:
                remote.recording = None
            process.kill()
            process.stdout.close()
            process.wait()

    def do_GET(self):
        remote = self.server.remote
        if (self.headers.get_all("Host") != [remote.authority]
                or self.headers.get_all("Origin", []) not in ([], [remote.origin])
                or self.headers.get("Sec-Fetch-Site") not in (None, "none", "same-origin")):
            return self.send_error(403)
        if self.path == "/" or (self.path == "/private" and remote.real is not None):
            page = INDEX
            if remote.real is not None:
                mode = "private" if self.path == "/private" else "demo"
                with remote.gate:
                    view = remote.select(mode)
                page = INDEX.replace(b'data-view=""', f'data-view="{view}" data-mode="{mode}"'.encode())
            return self.reply(page, "text/html; charset=utf-8")
        if self.path == "/player.mjs":
            return self.reply(PLAYER, "text/javascript; charset=utf-8")
        if self.path == "/stats":
            updated, mode, received, decoded = remote.stats
            return self.reply(json.dumps({
                "mode": mode, "received_fps": received, "decoded_fps": decoded,
                "age_seconds": round(monotonic() - updated, 1) if updated is not None else None,
            }).encode(), "application/json")
        if self.path not in ("/frame", "/video"):
            return self.send_error(404)
        with remote.gate:
            device = self.device()
        if device is None:
            return self.send_error(403)
        if not remote.capture.acquire(blocking=False):
            return self.send_error(429)
        try:
            if not device.matches_avd():
                return self.send_error(409 if remote.real is not None else 503)
            if self.path == "/video":
                return self.stream(device)
            with remote.gate:
                if self.device() is not device:
                    return self.send_error(403)
                image = device.adb("exec-out", "screencap", "-p", timeout=4)
                if not image.startswith(PNG_SIGNATURE):
                    return self.send_error(503)
                self.connection.settimeout(2)
                self.reply(image, "image/png")
        except (OSError, subprocess.SubprocessError):
            return self.send_error(503)
        finally:
            remote.capture.release()

    def do_POST(self):
        if self.path not in ("/key", "/stats", "/select"):
            return self.send_error(404)
        remote = self.server.remote
        if (self.headers.get_all("Host") != [remote.authority]
                or self.headers.get_all("Origin") != [remote.origin]
                or self.headers.get("Sec-Fetch-Site", "same-origin") != "same-origin"):
            return self.send_error(403)
        if (self.headers.get_all("Content-Length", []) not in ([], ["0"])
                or "Transfer-Encoding" in self.headers):
            return self.send_error(400)
        if self.path == "/select":
            return self.select_view(remote)
        with remote.gate:
            device = self.device()
        if device is None:
            return self.send_error(403)
        if self.path == "/stats":
            stats = re.fullmatch(r"(h264|png|waiting),([0-9]{1,3}),([0-9]{1,3})",
                                 self.headers.get("X-Popcorn-Stats", ""))
            if not stats:
                return self.send_error(400)
            with remote.gate:
                if self.device() is not device:
                    return self.send_error(403)
                remote.stats = (monotonic(), stats[1], int(stats[2]), int(stats[3]))
            self.send_response(204)
            return self.end_headers()
        key = KEYS.get(self.headers.get("X-Popcorn-Key"))
        if not key:
            return self.send_error(400)
        if not remote.control.acquire(blocking=False):
            return self.send_error(429)
        try:
            if not device.matches_avd():
                return self.send_error(409 if remote.real is not None else 503)
            with remote.gate:
                if self.device() is not device:
                    return self.send_error(403)
                device.adb("shell", "input", "keyevent", key, timeout=2)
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
    parser.add_argument("--real-serial", type=emulator_serial, help="identifiant du second émulateur")
    parser.add_argument("--real-avd", type=avd_name, help="nom exact du second AVD")
    parser.add_argument("--port", type=port_number, default=PORT, help=f"port local (par défaut {PORT})")
    args = parser.parse_args()
    if bool(args.real_serial) != bool(args.real_avd):
        parser.error("--real-serial et --real-avd doivent être fournis ensemble")
    if args.real_serial == args.serial or args.real_avd == args.avd:
        parser.error("Démo et Réel nécessitent deux émulateurs et noms d’AVD distincts")
    adb = find_adb()
    if not adb:
        raise SystemExit("ADB introuvable. Ajouter platform-tools au PATH ou définir ANDROID_HOME.")
    real = Remote(adb, args.real_serial, args.real_avd, args.port) if args.real_serial else None
    remote = Remote(adb, args.serial, args.avd, args.port, real)
    if real is None and not remote.matches_avd(timeout=5):
        raise SystemExit("Émulateur introuvable ou nom d’AVD différent. Vérifier --serial et --avd.")
    try:
        server = ThreadingHTTPServer((HOST, args.port), Handler)
    except OSError:
        raise SystemExit(f"Impossible d’écouter sur {remote.origin}/. Vérifier si le port est déjà utilisé.") from None
    with server:
        server.remote = remote
        print(f"Android TV · {remote.origin}/ · Ctrl+C pour fermer", flush=True)
        server.serve_forever()


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        pass
