"""NetEase adapter placeholder; approved API access required."""
from .registry import Track
class NetEaseSource:
    source_id = "netease"
    def search(self, keyword: str, limit: int = 30) -> list[Track]: return []
