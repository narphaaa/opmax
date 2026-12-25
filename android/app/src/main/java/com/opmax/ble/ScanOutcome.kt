package com.opmax.ble

/** Terminal scan readouts, including scans requested while a healthy link is already connected. */
internal object ScanOutcome {
    /** After 0, 1, 2… searches that found nothing: 30 s, doubling up to 15 minutes to spare the battery. */
    fun nextSearchDelayMs(emptySearches: Int): Long = minOf(30_000L shl emptySearches.coerceIn(0, 5), 900_000L)

    fun timeout(state: LiveState): LiveState = state.copy(
        scanning = false,
        statusNote = if (state.connected) "Search finished. Keeping the current strap connection."
        else "No strap found. Check it's charged and on your wrist, and that the " +
            "official WHOOP app isn't connected to it (a strap will only pair with one app " +
            "at a time). Then tap Connect again.",
    )

    fun failed(state: LiveState, failure: String): LiveState = state.copy(
        scanning = false,
        statusNote = "Scan failed: $failure. Try Connect again.",
    )
}
