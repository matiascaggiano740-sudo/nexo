package com.nexo.launcher

/** Identifies the screen edge whose dwell timer is currently armed. */
internal enum class HomeDragEdge {
    NONE, LEFT, RIGHT
}

/** Deterministic one-shot edge dwell logic, independent of Compose and Android input dispatch. */
internal class HomeDragEdgeDwellTracker(
    private val edgeThresholdPx: Float,
    private val dwellMillis: Long = 500L,
) {
    init {
        require(edgeThresholdPx >= 0f)
        require(dwellMillis > 0L)
    }

    private var enteredEdge = HomeDragEdge.NONE
    private var enteredAtMillis = 0L
    private var alreadyTriggered = false

    fun update(xPx: Float, widthPx: Float, uptimeMillis: Long): HomeDragEdge? {
        if (!xPx.isFinite() || !widthPx.isFinite() || widthPx <= 0f) {
            reset()
            return null
        }
        val nextEdge = when {
            xPx < edgeThresholdPx -> HomeDragEdge.LEFT
            xPx > widthPx - edgeThresholdPx -> HomeDragEdge.RIGHT
            else -> HomeDragEdge.NONE
        }
        if (nextEdge != enteredEdge) {
            enteredEdge = nextEdge
            enteredAtMillis = uptimeMillis
            alreadyTriggered = false
        }
        if (nextEdge == HomeDragEdge.NONE || alreadyTriggered) return null
        // A backward/invalid clock jump starts a fresh dwell instead of triggering immediately.
        if (uptimeMillis < enteredAtMillis) {
            enteredAtMillis = uptimeMillis
            return null
        }
        if (uptimeMillis - enteredAtMillis < dwellMillis) return null
        alreadyTriggered = true
        return nextEdge
    }

    fun reset() {
        enteredEdge = HomeDragEdge.NONE
        enteredAtMillis = 0L
        alreadyTriggered = false
    }
}
