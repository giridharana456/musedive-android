// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.pairing

import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class WindowsTransferTest {
    private val clear = "synthetic pairing テスト".toByteArray()
    private val code = List(8) { "aBaB" }.joinToString(" ")

    private fun fixture(): ByteArray {
        val header = "MUSDIVE1".toByteArray()
        val iv = ByteArray(12) { it.toByte() }
        val aes = Cipher.getInstance("AES/GCM/NoPadding")
        aes.init(Cipher.ENCRYPT_MODE, SecretKeySpec(ByteArray(16) { 0xab.toByte() }, "AES"), GCMParameterSpec(128, iv))
        aes.updateAAD(header)
        return header + iv + aes.doFinal(clear)
    }

    @Test fun acceptsGroupedHexAndReturnsExactBytes() {
        val file = fixture()
        assertContentEquals(clear, WindowsTransfer.open(file, code))
        assertContentEquals(clear, WindowsTransfer.open(file, code.replace(" ", "-")))
    }

    @Test fun rejectsOtherFilesWrongCodeTruncationAndChanges() {
        val file = fixture()
        assertFalse(WindowsTransfer.recognizes(clear))
        assertNull(WindowsTransfer.open(file, "0".repeat(32)))
        assertNull(WindowsTransfer.open(file, code.dropLast(1)))
        assertNull(WindowsTransfer.open(file.copyOf(WindowsTransfer.maxBytes + 1), code))
        assertNull(WindowsTransfer.open(file.copyOf(file.size - 1), code))
        for (index in listOf(0, 9, 20, file.lastIndex)) {
            val changed = file.copyOf()
            changed[index] = (file[index].toInt() xor 1).toByte()
            assertNull(WindowsTransfer.open(changed, code))
        }
    }
}
