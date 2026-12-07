from dataclasses import dataclass
from typing import Protocol, Optional
@dataclass
class Track:
    source_id: str
    track_id: str
    title: str
    artist: str = ""
    album: str = ""
    artwork_url: Optional[str] = None
    lyrics: Optional[str] = None
    stream_url: Optional[str] = None
    quality: Optional[str] = None
class MusicSource(Protocol):
    source_id: str
    def search(self, keyword: str, limit: int = 30) -> list[Track]: ...
class SourceRegistry:
    def __init__(self): self._sources: dict[str, MusicSource] = {}
    def register(self, source: MusicSource): self._sources[source.source_id] = source
    def available_sources(self) -> list[str]: return sorted(self._sources.keys())
    def search_all(self, keyword: str, limit_per_source: int = 20) -> list[Track]:
        results = []
        for source in self._sources.values():
            try: results.extend(source.search(keyword, limit_per_source))
            except Exception: continue
        return results
