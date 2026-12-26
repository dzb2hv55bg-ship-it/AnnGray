package ru.momento.app.data

internal object CaptureDuration {
    // At 30 fps a frame is about 33 ms. Leave room for the audio/container tail.
    private const val MIN_CAPTURE_MS = 1_900L
    private const val NOMINAL_MIN_MS = 2_000L
    private const val FINALIZATION_MARGIN_MS = 50L

    fun recorderLimit(maxDurationMs: Long): Long =
        maxDurationMs - FINALIZATION_MARGIN_MS

    fun canonicalDuration(measuredMs: Long, maxDurationMs: Long): Long? =
        if (measuredMs in MIN_CAPTURE_MS..maxDurationMs) measuredMs.coerceAtLeast(NOMINAL_MIN_MS) else null
}
