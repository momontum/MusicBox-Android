from .registry import SourceRegistry
from .demo_authorized_source import DemoAuthorizedSource
from .netease import NetEaseSource
from .qqmusic import QQMusicSource
from .kugou import KugouSource
from .kuwo import KuwoSource
from .apple_music import AppleMusicSource
_registry = SourceRegistry()
for provider in (NetEaseSource(), QQMusicSource(), KugouSource(), KuwoSource(),
                 AppleMusicSource(), DemoAuthorizedSource()):
    _registry.register(provider)
def available_sources(): return _registry.available_sources()
def search_tracks(keyword: str):
    return [{"source_id": t.source_id, "track_id": t.track_id, "title": t.title,
        "artist": t.artist, "album": t.album, "artwork_url": t.artwork_url,
        "lyrics": t.lyrics, "stream_url": t.stream_url, "quality": t.quality}
        for t in _registry.search_all(keyword)]
