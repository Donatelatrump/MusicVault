"""Persistent stream cache with stable keys (track.id) and TTL."""
import hashlib
import os
import sqlite3
import time
import threading
from pathlib import Path
from dataclasses import dataclass
from contextlib import closing


def stable_id(value: str) -> str:
    return hashlib.sha256(value.encode("utf-8", errors="surrogateescape")).hexdigest()[:32]


@dataclass
class CachedStream:
    url: str
    expires_at: float
    content_length: int = 0
    mime_type: str = ""


class StreamCache:
    URL_TTL = 3 * 60
    MAX_CACHE_SIZE = 1024 * 1024 * 1024

    def __init__(self, cache_dir: Path):
        self.cache_dir = cache_dir
        self.cache_dir.mkdir(parents=True, exist_ok=True)
        self.db_path = cache_dir / "streams.sqlite3"
        self._lock = threading.Lock()
        self._init_db()

    def _init_db(self):
        with closing(sqlite3.connect(self.db_path)) as conn:
            conn.execute("""
                CREATE TABLE IF NOT EXISTS streams (
                    track_id TEXT PRIMARY KEY,
                    url TEXT NOT NULL,
                    expires_at REAL NOT NULL,
                    content_length INTEGER DEFAULT 0,
                    mime_type TEXT DEFAULT '',
                    created_at REAL NOT NULL
                )
            """)
            conn.execute("""
                CREATE INDEX IF NOT EXISTS idx_expires_at ON streams(expires_at)
            """)
            conn.commit()

    def _key(self, track) -> str:
        return stable_id(track.id)

    def get(self, track) -> str | None:
        key = self._key(track)
        now = time.time()
        with closing(sqlite3.connect(self.db_path)) as conn:
            row = conn.execute(
                "SELECT url, expires_at FROM streams WHERE track_id = ?",
                (key,)
            ).fetchone()
        if row and row[1] > now:
            return row[0]
        if row:
            self.delete(track)
        return None

    def put(self, track, url: str, content_length: int = 0, mime_type: str = ""):
        key = self._key(track)
        now = time.time()
        expires_at = now + self.URL_TTL
        with closing(sqlite3.connect(self.db_path)) as conn:
            conn.execute("""
                INSERT OR REPLACE INTO streams (track_id, url, expires_at, content_length, mime_type, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
            """, (key, url, expires_at, content_length, mime_type, now))
            conn.commit()

    def delete(self, track):
        key = self._key(track)
        with closing(sqlite3.connect(self.db_path)) as conn:
            conn.execute("DELETE FROM streams WHERE track_id = ?", (key,))
            conn.commit()

    def invalidate(self, track):
        """Invalidate cached URL (e.g., after 403 error)."""
        self.delete(track)

    def prune_expired(self):
        now = time.time()
        with closing(sqlite3.connect(self.db_path)) as conn:
            conn.execute("DELETE FROM streams WHERE expires_at < ?", (now,))
            conn.commit()

    def cache_size(self) -> int:
        with closing(sqlite3.connect(self.db_path)) as conn:
            row = conn.execute("SELECT COALESCE(SUM(content_length), 0) FROM streams").fetchone()
        return row[0] if row else 0

    def clear(self):
        with closing(sqlite3.connect(self.db_path)) as conn:
            conn.execute("DELETE FROM streams")
            conn.commit()


class MediaCache:
    TTL = 24 * 60 * 60
    MAX_BYTES = 1024 * 1024 * 1024

    def __init__(self, cache_dir: Path):
        self.cache_dir = cache_dir
        self.cache_dir.mkdir(parents=True, exist_ok=True)
        self.db_path = cache_dir / "media.sqlite3"
        self._lock = threading.Lock()
        self._init_db()

    def _init_db(self):
        with closing(sqlite3.connect(self.db_path)) as conn:
            conn.execute("""
                CREATE TABLE IF NOT EXISTS media (
                    track_id TEXT PRIMARY KEY,
                    file_path TEXT NOT NULL,
                    size INTEGER NOT NULL,
                    mime_type TEXT DEFAULT '',
                    extension TEXT DEFAULT '',
                    last_access REAL NOT NULL,
                    created_at REAL NOT NULL
                )
            """)
            conn.execute("""
                CREATE INDEX IF NOT EXISTS idx_last_access ON media(last_access)
            """)
            conn.commit()

    def _key(self, track) -> str:
        return stable_id(track.id)

    def get_path(self, track) -> str | None:
        key = self._key(track)
        now = time.time()
        with closing(sqlite3.connect(self.db_path)) as conn:
            row = conn.execute(
                "SELECT file_path, size, last_access FROM media WHERE track_id = ?",
                (key,)
            ).fetchone()
        if row and now - row[2] < self.TTL:
            path = Path(row[0])
            if path.is_file() and path.stat().st_size >= 32768:
                self.touch(track)
                return str(path)
        if row:
            self.delete(track)
        return None

    def put(self, track, file_path: str, mime_type: str = "", extension: str = ""):
        key = self._key(track)
        now = time.time()
        size = Path(file_path).stat().st_size
        with closing(sqlite3.connect(self.db_path)) as conn:
            conn.execute("""
                INSERT OR REPLACE INTO media (track_id, file_path, size, mime_type, extension, last_access, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
            """, (key, file_path, size, mime_type, extension, now, now))
            conn.commit()

    def touch(self, track):
        key = self._key(track)
        now = time.time()
        with closing(sqlite3.connect(self.db_path)) as conn:
            conn.execute("UPDATE media SET last_access = ? WHERE track_id = ?", (now, key))
            conn.commit()

    def delete(self, track):
        key = self._key(track)
        with closing(sqlite3.connect(self.db_path)) as conn:
            row = conn.execute("SELECT file_path FROM media WHERE track_id = ?", (key,)).fetchone()
            if row:
                try:
                    Path(row[0]).unlink(missing_ok=True)
                except OSError:
                    pass
            conn.execute("DELETE FROM media WHERE track_id = ?", (key,))
            conn.commit()

    def prune(self):
        now = time.time()
        with closing(sqlite3.connect(self.db_path)) as conn:
            rows = conn.execute(
                "SELECT file_path FROM media WHERE last_access < ?",
                (now - self.TTL,)
            ).fetchall()
            for row in rows:
                try:
                    Path(row[0]).unlink(missing_ok=True)
                except OSError:
                    pass
            conn.execute("DELETE FROM media WHERE last_access < ?", (now - self.TTL,))
            total = conn.execute("SELECT COALESCE(SUM(size), 0) FROM media").fetchone()[0]
            if total > self.MAX_BYTES:
                rows = conn.execute(
                    "SELECT file_path FROM media ORDER BY last_access ASC"
                ).fetchall()
                for row in rows:
                    try:
                        Path(row[0]).unlink(missing_ok=True)
                    except OSError:
                        pass
                    conn.execute("DELETE FROM media WHERE file_path = ?", (row[0],))
                    total = conn.execute("SELECT COALESCE(SUM(size), 0) FROM media").fetchone()[0]
                    if total <= self.MAX_BYTES:
                        break
            conn.commit()

    def cache_size(self) -> int:
        with closing(sqlite3.connect(self.db_path)) as conn:
            row = conn.execute("SELECT COALESCE(SUM(size), 0) FROM media").fetchone()
        return row[0] if row else 0


class CombinedCache:
    def __init__(self, base_dir: Path):
        self.stream_cache = StreamCache(base_dir / "streams")
        self.media_cache = MediaCache(base_dir / "media")

    def get_stream_url(self, track) -> str | None:
        return self.stream_cache.get(track)

    def put_stream_url(self, track, url: str, content_length: int = 0, mime_type: str = ""):
        self.stream_cache.put(track, url, content_length, mime_type)

    def invalidate_stream_url(self, track):
        self.stream_cache.invalidate(track)

    def get_media_path(self, track) -> str | None:
        return self.media_cache.get_path(track)

    def put_media(self, track, file_path: str, mime_type: str = "", extension: str = ""):
        self.media_cache.put(track, file_path, mime_type, extension)

    def prune(self):
        self.stream_cache.prune_expired()
        self.media_cache.prune()

    def total_size(self) -> int:
        return self.stream_cache.cache_size() + self.media_cache.cache_size()