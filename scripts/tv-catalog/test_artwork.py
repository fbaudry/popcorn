"""Run from the repository root with python3 -m unittest discover -s scripts/tv-catalog."""

from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
import unittest

from artwork import MIME, render


class ArtworkTest(unittest.TestCase):
    def test_jpeg_formats(self):
        self.assertEqual(MIME, "image/jpeg")
        with TemporaryDirectory() as directory:
            sample = Path(directory) / "sample.jpg"
            for kind, width, height in (("logo", 256, 256), ("poster", 360, 540), ("wide", 640, 360)):
                with self.subTest(kind=kind):
                    sample.write_bytes(render(kind, 25, "L’Écho des marées", "Drame"))
                    properties = subprocess.check_output(
                        ["/usr/bin/sips", "-g", "format", "-g", "pixelWidth", "-g", "pixelHeight", str(sample)],
                        text=True,
                    )
                    self.assertIn("format: jpeg", properties)
                    self.assertIn(f"pixelWidth: {width}", properties)
                    self.assertIn(f"pixelHeight: {height}", properties)

    def test_titles_only_appear_on_logos_and_posters(self):
        for kind in ("logo", "poster", "wide"):
            first = render(kind, 37, "Les Hautes Îles", "Documentaire")
            second = render(kind, 37, "Les Étoiles froides", "Documentaire")
            self.assertEqual(first == second, kind == "wide")

    def test_concurrent_distinct_images_are_stable_across_workers(self):
        ids = range(1001, 1033)

        def poster(item_id):
            return render("poster", item_id, "À l’orée du bois", "Aventure")

        with ThreadPoolExecutor(max_workers=8) as executor:
            first = list(executor.map(poster, ids))
            render.cache_clear()
            second = list(executor.map(poster, ids))

        self.assertEqual(len(set(first)), len(ids))
        self.assertEqual(first, second)

    def test_unknown_format(self):
        with self.assertRaises(ValueError):
            render("banner", 1, "Une image", "Drame")


if __name__ == "__main__":
    unittest.main()
