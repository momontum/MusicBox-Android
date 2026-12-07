"""QQ Music adapter placeholder; approved API access required."""
from .registry import Track
class QQMusicSource:
    source_id = "qqmusic"
    def search(self, keyword: str, limit: int = 30) -> list[Track]: return []
