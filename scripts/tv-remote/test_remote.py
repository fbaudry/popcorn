"""Exercise the local TV remote without opening sockets or touching a device."""

import argparse
from io import BytesIO
from pathlib import Path
import subprocess
from types import SimpleNamespace
import unittest
from unittest.mock import patch

import remote

ADB = "simulated-adb"
SERIAL = "emulator-5560"
AVD = "Android_TV_Test"
TARGET = [ADB, "-s", SERIAL]
MATCH = b"Android_TV_Test\r\nOK\r\n"


@patch("remote.subprocess.check_output")
class RemoteTest(unittest.TestCase):
    def setUp(self):
        self.target = remote.Remote(ADB, SERIAL, AVD)

    def request(self, method, path, **headers):
        fields = {"Host": remote.AUTHORITY, **headers}
        lines = [f"{method} {path} HTTP/1.1", *(f"{name}: {value}" for name, value in fields.items()), "", ""]
        response = BytesIO()
        request = SimpleNamespace(
            makefile=lambda *_: BytesIO("\r\n".join(lines).encode()), sendall=response.write
        )
        remote.Handler(request, ("127.0.0.1", 1), SimpleNamespace(remote=self.target))
        head, _, body = response.getvalue().partition(b"\r\n\r\n")
        return int(head.split()[1]), head, body

    def post(self, key="up", path="/key", **headers):
        fields = {"Origin": remote.ORIGIN, "X-Popcorn-Key": key, **headers}
        return self.request("POST", path, **fields)[0]

    def test_remote_keys(self, run):
        for key, code in {
            "up": "DPAD_UP", "down": "DPAD_DOWN", "left": "DPAD_LEFT", "right": "DPAD_RIGHT",
            "ok": "DPAD_CENTER", "back": "BACK", "play": "MEDIA_PLAY_PAUSE",
        }.items():
            with self.subTest(key=key):
                run.reset_mock()
                run.side_effect = [MATCH, b""]
                self.assertEqual(self.post(key), 204)
                self.assertEqual([call.args[0] for call in run.call_args_list], [
                    [*TARGET, "emu", "avd", "name"],
                    [*TARGET, "shell", "input", "keyevent", code],
                ])

    def test_reject_unsafe_commands_before_adb(self, run):
        self.assertEqual(self.post(path="/frame"), 404)
        self.assertEqual(self.post(Host="example.org"), 403)
        self.assertEqual(self.post(Origin="https://example.org"), 403)
        self.assertEqual(self.request("POST", "/key")[0], 403)
        self.assertEqual(self.post(**{"Sec-Fetch-Site": "cross-site"}), 403)
        self.assertEqual(self.post("ok; id"), 400)
        self.assertEqual(self.post(**{"Content-Length": "1"}), 400)
        self.assertEqual(self.post(**{"Transfer-Encoding": "chunked"}), 400)
        with self.target.control:
            self.assertEqual(self.post(), 429)
        run.assert_not_called()

    def test_view_and_frame_on_loopback(self, run):
        status, headers, body = self.request("GET", "/")
        self.assertEqual(status, 200)
        self.assertIn(b"frame-ancestors 'none'", headers)
        self.assertIn(b"id=\"tv\"", body)
        run.assert_not_called()

        image = remote.PNG_SIGNATURE + b"simulated pixels"
        run.side_effect = [MATCH, image]
        status, headers, body = self.request("GET", "/frame")
        self.assertEqual(status, 200)
        self.assertIn(b"Content-Type: image/png", headers)
        self.assertEqual(body, image)
        self.assertEqual([call.args[0] for call in run.call_args_list], [
            [*TARGET, "emu", "avd", "name"], [*TARGET, "exec-out", "screencap", "-p"],
        ])

    def test_cross_origin_and_wrong_routes_never_capture(self, run):
        self.assertEqual(self.request("GET", "/frame", Host="example.org")[0], 403)
        self.assertEqual(self.request("GET", "/frame", Origin="https://example.org")[0], 403)
        self.assertEqual(self.request("GET", "/frame", **{"Sec-Fetch-Site": "cross-site"})[0], 403)
        self.assertEqual(self.request("GET", "/missing")[0], 404)
        run.assert_not_called()

    def test_wrong_device_or_unavailable(self, run):
        run.side_effect = [b"Other\nOK\n", subprocess.TimeoutExpired("adb", 1), OSError()]
        self.assertEqual(self.post(), 503)
        self.assertEqual(self.request("GET", "/frame")[0], 503)
        self.assertEqual(self.request("GET", "/frame")[0], 503)
        self.assertEqual([call.args[0] for call in run.call_args_list], [[*TARGET, "emu", "avd", "name"]] * 3)

    def test_capture_requires_png(self, run):
        run.side_effect = [MATCH, b"not an image"]
        self.assertEqual(self.request("GET", "/frame")[0], 503)

    def test_timeout_does_not_repeat_key_or_block_next_request(self, run):
        run.side_effect = [MATCH, subprocess.TimeoutExpired("adb", 2), MATCH, b""]
        self.assertEqual(self.post("ok"), 503)
        self.assertEqual(self.post("back"), 204)
        self.assertEqual(run.call_count, 4)


class ConfigurationTest(unittest.TestCase):
    def test_emulator_serial_must_be_explicit(self):
        self.assertEqual(remote.emulator_serial(SERIAL), SERIAL)
        for serial in ("", "physical-device", "127.0.0.1:5555", "emulator-0", "emulator-65536", "emulator-5560\n"):
            with self.subTest(serial=serial), self.assertRaises(argparse.ArgumentTypeError):
                remote.emulator_serial(serial)

    def test_avd_name_must_be_explicit(self):
        self.assertEqual(remote.avd_name(AVD), AVD)
        for name in ("", " ", "Android_TV_Test\n"):
            with self.subTest(name=name), self.assertRaises(argparse.ArgumentTypeError):
                remote.avd_name(name)

    @patch("remote.ThreadingHTTPServer")
    @patch("remote.subprocess.check_output", return_value=b"Other\r\nOK\r\n")
    @patch("remote.find_adb", return_value=ADB)
    def test_startup_rejects_mismatched_avd(self, find_adb, run, server):
        with patch("sys.argv", ["remote.py", "--serial", SERIAL, "--avd", AVD]):
            with self.assertRaisesRegex(SystemExit, "nom d’AVD différent"):
                remote.main()
        run.assert_called_once_with([*TARGET, "emu", "avd", "name"], timeout=5, stderr=subprocess.DEVNULL)
        server.assert_not_called()

    def test_adb_sdk_fallback(self):
        sdk = str(Path("example-sdk").resolve())
        with (patch.dict("remote.os.environ", {"ANDROID_HOME": sdk}, clear=True),
              patch("remote.shutil.which", side_effect=[None, "sdk-adb"]) as which):
            self.assertEqual(remote.find_adb(), "sdk-adb")
        self.assertEqual(Path(which.call_args.args[0]).parent, Path(sdk) / "platform-tools")


if __name__ == "__main__":
    unittest.main()
