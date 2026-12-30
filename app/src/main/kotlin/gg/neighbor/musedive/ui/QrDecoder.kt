// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.ui

import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.ResultPoint
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.GridSampler
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.decoder.Decoder
import com.google.zxing.qrcode.decoder.Version
import com.google.zxing.qrcode.detector.Detector
import com.google.zxing.qrcode.detector.FinderPattern
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/** One decoder per analyzer. YUV_420_888 has one byte per Y pixel, with optional row padding. */
internal class QrDecoder {
    private val decoder = Decoder()
    private val hints = mapOf(DecodeHintType.TRY_HARDER to true)
    private var pixels = ByteArray(0)

    fun decode(y: ByteBuffer, width: Int, height: Int, rowStride: Int): ByteArray? {
        require(width > 0 && height > 0 && rowStride >= width)
        require((height - 1L) * rowStride + width <= y.remaining())
        if (pixels.size != width * height) pixels = ByteArray(width * height)
        val plane = y.duplicate()
        try {
            if (width == rowStride) {
                plane.get(pixels)
            } else {
                // Some cameras omit the padding after the very last row.
                repeat(height) { row ->
                    plane.position(y.position() + row * rowStride)
                    plane.get(pixels, row * width, width)
                }
            }
            val source = PlanarYUVLuminanceSource(pixels, width, height, 0, 0, width, height, false)
            val matrix = HybridBinarizer(source).blackMatrix
            val detected = Detector(matrix).detect(hints)
            val text = try {
                decoder.decode(detected.bits).text
            } catch (_: ReaderException) {
                readScreen(matrix, detected.points.filterIsInstance<FinderPattern>()) ?: return null
            }
            return text.toByteArray(Charsets.UTF_8)
        } catch (_: ReaderException) {
            // No complete QR in this frame. Keep scanning.
            return null
        } finally {
            pixels.fill(0)
        }
    }

    // Windows fits the QR into 220 logical pixels. On dense codes uneven pixel rounding
    // can skew the detector's grid size even when it found all three corner markers.
    // For a flat, straight-on screen, retry a few nearby QR versions using those centers.
    private fun readScreen(matrix: BitMatrix, corners: List<FinderPattern>): String? {
        if (corners.size != 3) return null
        val (left, top, right) = corners
        val pitch = corners.sumOf { it.estimatedModuleSize.toDouble() } / 3
        val span = (ResultPoint.distance(top, right) + ResultPoint.distance(top, left)) / 2
        // A QR side has 17 + 4v modules. The centers are 3.5 modules in from each edge.
        val version = ((span / pitch - 10) / 4).roundToInt()
        for (candidate in listOf(version, version - 1, version + 1, version - 2, version + 2)) {
            if (candidate !in 1..40) continue
            val size = Version.getVersionForNumber(candidate).dimensionForVersion
            val near = 3.5f
            val far = size - near
            try {
                val grid = GridSampler.getInstance().sampleGrid(
                    matrix, size, size, near, near, far, near, far, far, near, far,
                    top.x, top.y, right.x, right.y,
                    right.x + left.x - top.x, right.y + left.y - top.y, left.x, left.y,
                )
                return decoder.decode(grid).text
            } catch (_: ReaderException) {
                continue
            }
        }
        return null
    }
}
