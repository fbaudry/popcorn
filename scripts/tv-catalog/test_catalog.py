"""Invariants used by search, Room refresh, the guide and episode queues."""
from base64 import b64decode
import unittest
from unittest.mock import patch

from catalog import Catalog, LISTS


class CatalogTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.catalog = Catalog()

    def test_complete_distinct_lists_and_filters(self):
        titles = set()
        for action, kind in LISTS.items():
            items = self.catalog.query(dict(action=action))
            categories = self.catalog.query(dict(action=f"get_{kind}_categories"))
            counts = {"live": (240, 12), "vod": (1200, 20), "series": (360, 12)}
            self.assertEqual((len(items), len(categories)), counts[kind])
            self.assertEqual(len({c["category_name"] for c in categories}), len(categories))
            for category in categories:
                cat_id = category["category_id"]
                expected = [item for item in items if item["category_id"] == cat_id]
                self.assertEqual(len(expected), len(items) // len(categories))
                self.assertEqual(self.catalog.query(dict(action=action, category_id=cat_id)), expected)
            for item in items:
                item_id = item.get("stream_id", item.get("series_id"))
                title, genre = self.catalog.art("logo" if kind == "live" else "poster", item_id)
                self.assertIn(title, item["name"])
                self.assertNotIn(title, titles)
                titles.add(title)
                self.assertTrue(genre)
        self.assertEqual(self.catalog.artwork, Catalog().artwork)

    def test_movie_details(self):
        for movie_id in self.catalog.movies:
            movie = self.catalog.query(dict(action="get_vod_info", vod_id=str(movie_id)))
            self.assertEqual(movie["movie_data"]["stream_id"], movie_id)
            info = movie["info"]
            self.assertEqual(info["movie_image"], movie["movie_data"]["stream_icon"])
            for key in ("plot", "genre", "releasedate", "cast", "duration_secs", "backdrop_path"):
                self.assertTrue(info[key])

    def test_episodes_are_ordered_and_globally_unique(self):
        ids = set()
        for series_id in self.catalog.shows:
            result = self.catalog.query(dict(action="get_series_info", series_id=str(series_id)))
            for season in result["seasons"]:
                number = season["season_number"]
                episodes = result["episodes"][str(number)]
                self.assertEqual(len(episodes), season["episode_count"])
                for index, episode in enumerate(episodes, 1):
                    self.assertEqual((episode["season"], episode["episode_num"]), (number, index))
                    self.assertNotIn(episode["id"], ids)
                    ids.add(episode["id"])
                    self.assertIsNotNone(self.catalog.art("wide", int(episode["id"])))
        self.assertEqual(len(ids), 7212)

    @patch("catalog.time.time", return_value=1800000000)
    def test_full_and_short_guide_agree_even_at_slot_boundary(self, clock):
        for stream_id in self.catalog.channels:
            params = dict(stream_id=str(stream_id), limit="3")
            full = self.catalog.query(dict(params, action="get_simple_data_table"))["epg_listings"]
            short = self.catalog.query(dict(params, action="get_short_epg"))["epg_listings"]
            self.assertEqual(len(short), 3)
            self.assertEqual([item for item in full if item["now_playing"]], [short[0]])
            self.assertLessEqual(short[0]["start_timestamp"], clock.return_value)
            self.assertGreater(short[0]["stop_timestamp"], clock.return_value)
            self.assertTrue(b64decode(short[0]["title"]).decode())
            self.assertTrue(all(a["stop_timestamp"] == b["start_timestamp"] for a, b in zip(full, full[1:])))

    def test_invalid_queries(self):
        self.assertEqual(self.catalog.query(dict(action="get_series", category_id="-1")), [])
        self.assertEqual(self.catalog.query(dict(action="get_series_info", series_id="no")), {})
        self.assertEqual(self.catalog.query(dict(action="get_vod_info", vod_id="9" * 5000)), {})
        self.assertEqual(self.catalog.query(dict(action="get_short_epg", stream_id="1")), {"epg_listings": []})
        self.assertIsNone(self.catalog.art("poster", 10001))
        self.assertIsNone(self.catalog.art("wide", 30000999))
