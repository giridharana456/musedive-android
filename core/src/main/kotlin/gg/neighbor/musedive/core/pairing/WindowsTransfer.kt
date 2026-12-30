// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.pairing

import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Local Muse Pair file. The QR JSON must still pass PairingImport after authenticated decryption. */
object WindowsTransfer {
    private val header = "MUSDIVE1".toByteArray()
    private const val NONCE = 12
    private const val TAG = 16
    private val offset = header.size + NONCE
    val maxBytes = offset + PairingFile.MAX_BYTES + TAG

    fun recognizes(file: ByteArray): Boolean =
        file.size in (offset + TAG + 1)..maxBytes && header.indices.all { file[it] == header[it] }

    fun open(file: ByteArray, code: String): ByteArray? {
        val hex = code.filterNot { it == ' ' || it == '-' }
        if (!recognizes(file) || !hex.matches(Regex("[a-fA-F0-9]{32}"))) return null
        val key = ByteArray(16) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(8 * TAG, file, header.size, NONCE))
            cipher.updateAAD(header)
            cipher.doFinal(file, offset, file.size - offset)
        } catch (_: GeneralSecurityException) {
            null
        } finally {
            key.fill(0)
        }
    }
}
