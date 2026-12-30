// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive

import androidx.camera.core.CameraState
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import gg.neighbor.musedive.core.pairing.PairingFile
import gg.neighbor.musedive.pairing.PairingImport
import gg.neighbor.musedive.ui.QrDecoder
import gg.neighbor.musedive.ui.cameraErrorText
import gg.neighbor.musedive.ui.qrImportText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.nio.ByteBuffer

@RunWith(RobolectricTestRunner::class)
class QrImportTest {
    @Test fun rejectsWebLinks() = rejected("https://example.org", PairingFile.Reason.NOT_JSON)

    @Test fun rejectsMissingRequiredFieldsBeforeConnecting() = rejected(
        """{"node_id":"fake","access_token":"fake","sdk_token":"mgst_fakefakefake"}""",
        PairingFile.Reason.MISSING_FIELD,
    )

    @Test fun rejectsOtherHostsBeforeConnecting() = rejected(
        """{"node_id":"fake","access_token":"fake","refresh_token":"fake","sdk_token":"mgst_fakefakefake","api_url":"https://example.org"}""",
        PairingFile.Reason.HOST_NOT_ALLOWED,
    )

    @Test fun rejectsUntrustedNoiseHostBeforeConnecting() = rejected(
        """{"node_id":"fake","access_token":"fake","refresh_token":"fake","sdk_token":"mgst_fakefakefake","noise_host":"evil.example"}""",
        PairingFile.Reason.HOST_NOT_ALLOWED,
    )

    @Test fun parsesMusePairQrJsonWithAllNineFields() {
        val payload = """{"access_token":"fake-access","api_url":"https://api.muse.ai","api_url_v2":"https://hatch-api.meta.ai","node_id":"gadget-0a1b2c","noise_host":"hatch.metaaivm.com","preferred_vm_id":"vm-abc","refresh_token":"fake-refresh","sdk_token":"mgst_fakefakefake","username":"muse-user"}"""
        val parsed = PairingFile.parse(scan(payload)) as PairingFile.Result.Ok
        assertEquals("gadget-0a1b2c", parsed.record.nodeId)
        assertEquals("fake-access", parsed.record.accessToken)
        assertEquals("fake-refresh", parsed.record.refreshToken)
        assertEquals("mgst_fakefakefake", parsed.record.sdkToken)
        assertEquals("muse-user", parsed.record.username)
        assertEquals("https://api.muse.ai", parsed.record.apiUrl)
        assertEquals("https://hatch-api.meta.ai", parsed.record.apiUrlV2)
        assertEquals("hatch.metaaivm.com", parsed.record.noiseHost)
        assertEquals("vm-abc", parsed.record.preferredVmId)
    }

    @Test fun successfulScanWithNoNetworkAndInvalidCodesGiveDistinctGuidance() {
        assertEquals(R.string.qr_offline, qrImportText(PairingImport.Result.NoNetwork))
        assertEquals(R.string.pair_error_auth, qrImportText(PairingImport.Result.AuthFailed))
        val wrongCode = PairingImport.Result.Rejected(PairingFile.Reason.NOT_JSON)
        val untrusted = PairingImport.Result.Rejected(PairingFile.Reason.HOST_NOT_ALLOWED)
        assertEquals(R.string.qr_wrong_code, qrImportText(wrongCode))
        assertEquals(R.string.pair_error_host, qrImportText(untrusted))
    }

    @Test fun cameraFailuresUseOnlyKnownMessages() {
        assertEquals(R.string.qr_camera_busy, cameraErrorText(CameraState.ERROR_MAX_CAMERAS_IN_USE))
        assertEquals(R.string.qr_camera_busy, cameraErrorText(CameraState.ERROR_CAMERA_IN_USE))
        assertEquals(R.string.qr_camera_disabled, cameraErrorText(CameraState.ERROR_CAMERA_DISABLED))
        assertEquals(R.string.qr_camera_error, cameraErrorText(-1))
    }

    @Test fun noCodeThenRotatedDenseCodeWithPaddingAndUnicode() {
        val decoder = QrDecoder()
        assertNull(decoder.decode(ByteBuffer.allocate(800 * 600), 800, 600, 800))
        val value = "テスト用 " + "abcdefgh".repeat(145)
        assertArrayEquals(value.toByteArray(), scan(value, decoder, padding = 16, rotated = true))
    }

    @Test fun denseCodeScaledToWindows220LogicalPixels() {
        val text = "local test ".repeat(125)
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 1, 1)
        val size = 710
        val display = 220
        fun module(coordinate: Int) = (2 * (coordinate * display / size) + 1) * matrix.width / (2 * display)
        val y = ByteBuffer.allocate(size * size)
        repeat(size) { row ->
            repeat(size) { col ->
                y.put(row * size + col, if (matrix[module(col), module(row)]) 10 else -17)
            }
        }
        assertArrayEquals(text.toByteArray(), QrDecoder().decode(y, size, size, size))
    }

    @Test fun ignoresNonQrBarcodes() {
        val matrix = com.google.zxing.oned.Code128Writer().encode("123456789", BarcodeFormat.CODE_128, 400, 200)
        val y = ByteBuffer.allocate(400 * 200)
        repeat(200) { row -> repeat(400) { col -> y.put(if (matrix[col, row]) 0 else -1) } }
        y.rewind()
        assertNull(QrDecoder().decode(y, 400, 200, 400))
    }

    private fun scan(
        text: String,
        decoder: QrDecoder = QrDecoder(),
        padding: Int = 0,
        rotated: Boolean = false,
    ): ByteArray {
        val size = 620
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        ))
        val stride = size + padding
        val y = ByteBuffer.allocateDirect(3 + stride * size - padding)
        y.position(3)
        repeat(size) { row ->
            repeat(size) { col ->
                val black = if (rotated) matrix[row, size - col - 1] else matrix[col, row]
                y.put(3 + stride * row + col, if (black) 16 else -21)
            }
        }
        val bytes = requireNotNull(decoder.decode(y, size, size, stride))
        assertEquals(3, y.position())
        return bytes
    }

    @Test fun importTextRejectsBlank() = runBlocking {
        assertEquals(PairingImport.Result.Unreadable, PairingImport.importText(RuntimeEnvironment.getApplication(), "   \n  "))
    }

    @Test fun importTextRejectsOversizedPayload() = runBlocking {
        val huge = "a".repeat(PairingFile.MAX_BYTES + 1)
        val result = PairingImport.importText(RuntimeEnvironment.getApplication(), huge, newOnly = true)
        assertEquals(PairingFile.Reason.TOO_LARGE, (result as PairingImport.Result.Rejected).reason)
    }

    @Test fun importTextRejectsOtherHostsBeforeConnecting() = runBlocking {
        val payload = """  {"node_id":"fake","access_token":"fake","refresh_token":"fake","api_url":"https://example.org"}  """
        val result = PairingImport.importText(RuntimeEnvironment.getApplication(), payload, newOnly = true)
        assertEquals(PairingFile.Reason.HOST_NOT_ALLOWED, (result as PairingImport.Result.Rejected).reason)
    }

    private fun rejected(code: String, reason: PairingFile.Reason) = runBlocking {
        val result = PairingImport.importBytes(RuntimeEnvironment.getApplication(), scan(code), newOnly = true)
        assertEquals(reason, (result as PairingImport.Result.Rejected).reason)
    }
}
