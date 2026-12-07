"""Kugou adapter placeholder; approved API access required."""
from .registry import Track
class KugouSource:
    source_id = "kugou"
    def search(self, keyword: str, limit: int = 30) -> list[Track]: return []
