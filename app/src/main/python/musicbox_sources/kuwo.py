"""Kuwo adapter placeholder; approved API access required."""
from .registry import Track
class KuwoSource:
    source_id = "kuwo"
    def search(self, keyword: str, limit: int = 30) -> list[Track]: return []
