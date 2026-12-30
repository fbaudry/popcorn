"""Exercise the local TV remote without opening sockets or touching a device."""

import argparse
from io import BytesIO
import json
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
        fields = {"Host": self.target.authority, **headers}
        lines = [f"{method} {path} HTTP/1.1", *(f"{name}: {value}" for name, value in fields.items()), "", ""]
        response = BytesIO()
        request = SimpleNamespace(
            makefile=lambda *_: BytesIO("\r\n".join(lines).encode()), sendall=response.write, settimeout=lambda _: None
        )
        remote.Handler(request, ("127.0.0.1", 1), SimpleNamespace(remote=self.target))
        head, _, body = response.getvalue().partition(b"\r\n\r\n")
        return int(head.split()[1]), head, body

    def post(self, key="up", path="/key", **headers):
        fields = {"Origin": self.target.origin, "X-Popcorn-Key": key, **headers}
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
        self.assertIn(b'./player.mjs', body)
        status, headers, body = self.request("GET", "/player.mjs")
        self.assertEqual(status, 200)
        self.assertIn(b"text/javascript", headers)
        self.assertIn(b"VideoDecoder", body)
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

    @patch("remote.subprocess.Popen")
    def test_video_uses_exact_emulator_and_closes_process(self, popen, run):
        run.return_value = MATCH
        data = b"\x00\x00\x00\x01\x67\x42\xc0\x29" + bytes(80000)
        process = popen.return_value
        process.stdout = BytesIO(data)
        status, headers, body = self.request("GET", "/video")
        self.assertEqual(status, 200)
        self.assertIn(b"Content-Type: video/h264", headers)
        self.assertNotIn(b"Content-Length", headers)
        self.assertEqual(body, data)
        self.assertEqual(run.call_args.args[0], [*TARGET, "emu", "avd", "name"])
        self.assertEqual(popen.call_args.args[0], [
            *TARGET, "exec-out", "screenrecord", "--output-format=h264", "--bit-rate", "5000000",
            "--time-limit", "180", "-",
        ])
        self.assertTrue(process.stdout.closed)
        process.kill.assert_called_once()
        process.wait.assert_called_once()
        self.assertFalse(self.target.capture.locked())

    @patch("remote.subprocess.Popen")
    def test_video_rejects_bad_origin_busy_or_changed_device(self, popen, run):
        self.target = remote.Remote(ADB, SERIAL, AVD, 38917)
        self.assertEqual(self.request("GET", "/video", Host="127.0.0.1:38915")[0], 403)
        self.assertEqual(self.request("GET", "/video", Origin="http://127.0.0.1:38915")[0], 403)
        with self.target.capture:
            for path in ("/video", "/frame"):
                self.assertEqual(self.request("GET", path)[0], 429)
        run.assert_not_called()
        run.return_value = b"Other\nOK\n"
        self.assertEqual(self.request("GET", "/video")[0], 503)
        popen.assert_not_called()
        self.assertFalse(self.target.capture.locked())

    @patch("remote.subprocess.Popen")
    def test_video_transport_error_releases_capture_and_rechecks_avd(self, popen, run):
        run.side_effect = [MATCH, b"Other\nOK\n"]
        process = popen.return_value
        process.stdout.read.side_effect = BrokenPipeError()
        self.assertEqual(self.request("GET", "/video")[0], 200)
        process.kill.assert_called_once()
        process.wait.assert_called_once()
        self.assertEqual(self.request("GET", "/video")[0], 503)
        self.assertEqual(run.call_count, 2)
        self.assertEqual(popen.call_count, 1)

    def test_only_local_numeric_stats_are_accepted(self, run):
        values = {"X-Popcorn-Stats": "h264,29,28"}
        self.assertEqual(self.request("POST", "/stats", **values)[0], 403)
        self.assertEqual(self.post(path="/stats", Origin="http://bad", **values), 403)
        self.assertEqual(self.request("GET", "/stats", Host="example.org")[0], 403)
        for invalid in ("text", "h264,-1,1", "png,1000,1", "h264,3,4,5"):
            self.assertEqual(self.post(path="/stats", **{"X-Popcorn-Stats": invalid}), 400)
        self.assertIsNone(json.loads(self.request("GET", "/stats")[2])["age_seconds"])
        with patch("remote.monotonic", side_effect=[10, 11.5]):
            self.assertEqual(self.post(path="/stats", **values), 204)
            self.assertEqual(json.loads(self.request("GET", "/stats")[2]), {
                "mode": "h264", "received_fps": 29, "decoded_fps": 28, "age_seconds": 1.5,
            })
        run.assert_not_called()

    def test_timeout_does_not_repeat_key_or_block_next_request(self, run):
        run.side_effect = [MATCH, subprocess.TimeoutExpired("adb", 2), MATCH, b""]
        self.assertEqual(self.post("ok"), 503)
        self.assertEqual(self.post("back"), 204)
        self.assertEqual(run.call_count, 4)


class ConfigurationTest(unittest.TestCase):
    def test_port_range(self):
        self.assertEqual(remote.port_number("38917"), 38917)
        for port in ("0", "65536", "1234/abc", "-1", "", "1234\n"):
            with self.subTest(port=port), self.assertRaises(argparse.ArgumentTypeError):
                remote.port_number(port)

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
