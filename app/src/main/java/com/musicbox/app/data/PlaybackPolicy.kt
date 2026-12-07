package com.musicbox.app.data
object PlaybackPolicy {
    const val DEFAULT_STREAM_CACHE_BYTES: Long = 500L * 1024L * 1024L
    const val CACHE_POLICY = "SMART"
    const val QUALITY_POLICY = "AUTO"
    fun shouldPersistStreamToDownloads(): Boolean = false
}
