"""Deterministic, local-only Xtream fixture for the Android TV lab."""
from base64 import b64encode
from datetime import datetime, timezone
import time

from fixtures import ENDINGS, EPISODES, FILM_STORIES, FIRST_NAMES, GENRES, LAST_NAMES, TV, TWISTS

# The Android emulator maps this IP to the host's loopback interface.
ART = "http://10.0.2.2:38914/art/v1"
LISTS = {"get_live_streams": "live", "get_vod_streams": "vod", "get_series": "series"}
CATEGORIES = {f"get_{kind}_categories": kind for kind in LISTS.values()}


def person(seed):
    return f"{FIRST_NAMES[seed % len(FIRST_NAMES)]} {LAST_NAMES[seed // len(FIRST_NAMES) % len(LAST_NAMES)]}"


def media_title(genre_index, rank, series):
    _, movie, show, stems, _ = GENRES[genre_index]
    if rank == 0:
        return show if series else movie
    # Interleave rather than exhausting a single stem at a time.
    index = rank + (60 if series else 0)
    stem = stems.split("|")[index % 10]
    ending = ENDINGS[(index // 10 + index % 10 * 7 + genre_index * 11) % len(ENDINGS)]
    return f"{stem} {ending}"


def image_url(kind, item_id):
    return f"{ART}/{kind}/{item_id}.jpg"


def seasons_for(series_id):
    return 1 + (series_id * 7 + 2) % 4


def episodes_for(series_id, season):
    return 6 + (series_id + season) % 4


def series_info(item):
    series_id = item["series_id"]
    minutes = 24 + series_id % 32
    info = dict(item, episode_run_time=str(minutes), backdrop_path=[image_url("wide", series_id)])
    seasons, episodes = [], {}
    offset = 0
    for season in range(1, seasons_for(series_id) + 1):
        count = episodes_for(series_id, season)
        seasons.append(dict(id=series_id * 10 + season, name=f"Saison {season}",
                            season_number=season, episode_count=count))
        entries = []
        for number in range(1, count + 1):
            title = EPISODES[(series_id + offset) % len(EPISODES)]
            episode_id = series_id * 1000 + season * 100 + number
            entries.append(dict(
                id=str(episode_id), episode_num=number, season=season, title=title,
                container_extension="mp4", info=dict(
                    movie_image=image_url("wide", episode_id), duration_secs=minutes * 60,
                    plot=f"{title}. {TWISTS[offset % len(TWISTS)].format(name=person(episode_id))}")))
            offset += 1
        episodes[str(season)] = entries
    return dict(info=info, seasons=seasons, episodes=episodes)


class Catalog:
    def __init__(self):
        self.items = {kind: [] for kind in LISTS.values()}
        self.categories = {kind: [] for kind in LISTS.values()}
        self.movies, self.shows, self.channels = {}, {}, {}
        self.artwork = {}
        self._live()
        today = datetime.now(timezone.utc)
        self._media("vod", 60, today)
        self._media("series", 30, today)

    def category(self, kind, category_id, name):
        self.categories[kind].append(dict(category_id=str(category_id), category_name=name, parent_id=0))

    def _live(self):
        for group, (genre, brands, editions, _, _) in enumerate(TV):
            self.category("live", 100 + group, genre)
            for i, brand in enumerate(brands.split("|")):
                for j, edition in enumerate(editions.split("|")):
                    number = group * 20 + i * 4 + j + 1
                    stream_id = 10000 + number
                    title = f"{brand} {edition}"
                    self.artwork[stream_id] = (title, genre)
                    self.channels[stream_id] = group
                    self.items["live"].append(dict(
                        num=number, stream_id=stream_id, category_id=str(100 + group),
                        stream_type="live", name=title, stream_icon=image_url("logo", stream_id),
                        epg_channel_id=f"lab.{stream_id}"))

    def _media(self, kind, count, today):
        series = kind == "series"
        base = 300 if series else 200
        genres = [index for index, row in enumerate(GENRES) if not series or row[2]]
        for g in genres:
            self.category(kind, base + g, GENRES[g][0])
        for rank in range(count):
            for g in genres:
                genre, _, _, _, premise = GENRES[g]
                number = rank * len(genres) + g + 1
                item_id = base * 100 + g * 100 + rank
                title = media_title(g, rank, series)
                self.artwork[item_id] = (title, genre)
                seed = rank * 137 + g * 73 + base
                opening = premise if series else FILM_STORIES[genre].format(name=person(seed * 11))
                plot = opening + " " + TWISTS[seed % len(TWISTS)].format(name=person(seed))
                release = f"{today.year - 1 - seed % 24:04d}-{1 + seed % 12:02d}-{1 + seed % 28:02d}"
                # The first page mixes genres. Several language tags also exercise filtering.
                lang = ["FR", "VOSTFR", "MULTI", "EN", "ES", "IT", "DE"][rank % 7] if rank >= 8 else "FR"
                name = f"[{lang}] {title} ({release[:4]})"
                poster = image_url("poster", item_id)
                rating = f"{(52 + seed % 46) / 10:.1f}"
                added = str(int(today.timestamp()) - number * 3600)
                shared = dict(num=number, category_id=str(base + g), name=name, rating=rating)
                if series:
                    item = dict(shared, series_id=item_id, cover=poster, genre=genre, plot=plot,
                                releaseDate=release, last_modified=added)
                    self.shows[item_id] = item
                else:
                    item = dict(shared, stream_id=item_id, stream_icon=poster, stream_type="movie",
                                container_extension="mp4", added=added)
                    info = dict(name=title, plot=plot, genre=genre, rating=rating, releasedate=release,
                                movie_image=poster, backdrop_path=[image_url("wide", item_id)],
                                duration_secs=(78 + seed % 73) * 60, director=person(seed * 3),
                                cast=", ".join(person(seed + i * 37) for i in range(1, 5)))
                    self.movies[item_id] = dict(info=info, movie_data=item)
                self.items[kind].append(item)

    def art(self, kind, item_id):
        if kind == "wide" and item_id // 1000 in self.shows:
            series_id, code = divmod(item_id, 1000)
            season, episode = divmod(code, 100)
            if 1 <= season <= seasons_for(series_id) and 1 <= episode <= episodes_for(series_id, season):
                return self.artwork[series_id]
        if (kind == "logo" and item_id in self.channels) or (
                kind in ("poster", "wide") and (item_id in self.movies or item_id in self.shows)):
            return self.artwork[item_id]

    def guide(self, stream_id, short, limit):
        if stream_id not in self.channels:
            return {"epg_listings": []}
        group = self.channels[stream_id]
        _, _, _, shows, description = TV[group]
        titles = shows.split("|")
        now = int(time.time())
        duration = (30, 45, 60, 90)[stream_id % 4] * 60
        slot = now // duration
        entries = []
        # The full guide also covers yesterday and tomorrow. Short starts at 'now'.
        if short:
            slots = range(slot, slot + min(100, max(1, limit)))
        else:
            slots = range(slot - 86400 // duration, slot + 172800 // duration)
        for index in slots:
            start = index * duration
            title = titles[(index + stream_id) % len(titles)]
            if group in (3, 4) and index % 2 == 0:
                kind = "vod" if group == 3 else "series"
                media = self.items[kind][(index + stream_id) % len(self.items[kind])]
                title = self.artwork[media.get("stream_id", media.get("series_id"))][0]
            entries.append(dict(id=f"{stream_id}-{start}", start_timestamp=start,
                                stop_timestamp=start + duration, now_playing=int(index == slot),
                                title=b64encode(title.encode()).decode(),
                                description=b64encode(description.encode()).decode()))
        return {"epg_listings": entries}

    def query(self, params):
        def number(key, default=0):
            value = params.get(key, "")
            return int(value) if value.isascii() and value.isdigit() and len(value) <= 10 else default

        action = params.get("action")
        if not action:
            return {"user_info": {"auth": 1, "status": "Active"}, "server_info": {"timezone": "Europe/Paris"}}
        if action in CATEGORIES:
            return self.categories[CATEGORIES[action]]
        if action in LISTS:
            items = self.items[LISTS[action]]
            category = params.get("category_id")
            return [item for item in items if item["category_id"] == category] if category else items
        if action == "get_vod_info":
            return self.movies.get(number("vod_id"), {})
        if action == "get_series_info":
            item = self.shows.get(number("series_id"))
            return series_info(item) if item else {}
        if action in ("get_short_epg", "get_simple_data_table"):
            return self.guide(number("stream_id"), action == "get_short_epg", number("limit", 12))
        return []
