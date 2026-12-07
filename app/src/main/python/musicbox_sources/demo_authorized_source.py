from .registry import Track
class DemoAuthorizedSource:
    source_id = "demo"
    def search(self, keyword: str, limit: int = 30) -> list[Track]:
        if not keyword.strip(): return []
        return [Track(source_id="demo", track_id="demo-001",
            title=f"示例搜索结果：{keyword}", artist="MusicBox Demo",
            album="开发测试专辑")][:limit]
