"""Use Apple Music API for permitted metadata and MusicKit for Android playback."""
from .registry import Track
class AppleMusicSource:
    source_id = "apple_music"
    def search(self, keyword: str, limit: int = 30) -> list[Track]: return []
