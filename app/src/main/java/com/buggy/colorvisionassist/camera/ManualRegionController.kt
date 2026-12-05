package com.buggy.colorvisionassist.camera

import android.graphics.RectF

/**
 * Stores a manually selected camera region.
 *
 * Coordinates are normalized between 0 and 1.
 * The controller safely shares selection state
 * between the UI and camera analysis threads.
 */
class ManualRegionController {

    data class RegionState(
        val manualMode: Boolean = false,
        val region: RectF? = null,
        val revision: Long = 0L
    )

    @Volatile
    private var currentState = RegionState()

    /**
     * Enable manual selection mode.
     *
     * Automatic detection will be suspended
     * while the user selects a region.
     */
    @Synchronized
    fun startSelection() {

        currentState = RegionState(
            manualMode = true,
            region = null,
            revision = currentState.revision + 1
        )
    }

    /**
     * Save a normalized rectangular region.
     *
     * Returns false if the region is invalid
     * or too small.
     */
    @Synchronized
    fun setRegion(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float
    ): Boolean {

        if (
            !left.isFinite() ||
            !top.isFinite() ||
            !right.isFinite() ||
            !bottom.isFinite()
        ) {
            return false
        }

        val normalizedLeft =
            minOf(left, right).coerceIn(0f, 1f)

        val normalizedTop =
            minOf(top, bottom).coerceIn(0f, 1f)

        val normalizedRight =
            maxOf(left, right).coerceIn(0f, 1f)

        val normalizedBottom =
            maxOf(top, bottom).coerceIn(0f, 1f)

        val width =
            normalizedRight - normalizedLeft

        val height =
            normalizedBottom - normalizedTop

        if (
            width < MIN_REGION_SIZE ||
            height < MIN_REGION_SIZE
        ) {
            return false
        }

        currentState = RegionState(
            manualMode = true,

            region = RectF(
                normalizedLeft,
                normalizedTop,
                normalizedRight,
                normalizedBottom
            ),

            revision = currentState.revision + 1
        )

        return true
    }

    /**
     * Clear manual selection and return
     * to automatic object detection.
     */
    @Synchronized
    fun clearRegion() {

        currentState = RegionState(
            manualMode = false,
            region = null,
            revision = currentState.revision + 1
        )
    }

    /**
     * Obtain a consistent snapshot of the
     * current selection state.
     */
    fun getState(): RegionState {

        val state = currentState

        return RegionState(
            manualMode = state.manualMode,

            region = state.region?.let {
                RectF(it)
            },

            revision = state.revision
        )
    }

    companion object {

        private const val MIN_REGION_SIZE =
            0.03f
    }
}

