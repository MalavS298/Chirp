package com.example.chirp.nfc

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build

enum class NfcHardwareStatus {
    READY,
    DISABLED,
    UNAVAILABLE
}

/**
 * Reads the hardware UID of virtually any RFID/NFC card, sticker, key fob, or NTAG tag
 * (just like Bloom / Brick physical focus cards).
 */
object NfcHelper {

    fun status(context: Context): NfcHardwareStatus {
        val adapter = NfcAdapter.getDefaultAdapter(context) ?: return NfcHardwareStatus.UNAVAILABLE
        return if (adapter.isEnabled) NfcHardwareStatus.READY else NfcHardwareStatus.DISABLED
    }

    fun formatTagUid(tag: Tag?): String? {
        val bytes = tag?.id ?: return null
        if (bytes.isEmpty()) return null
        return bytes.joinToString(":") { b -> "%02X".format(b) }
    }

    fun extractUidFromIntent(intent: Intent?): String? {
        if (intent == null) return null
        val action = intent.action ?: return null
        if (action != NfcAdapter.ACTION_TAG_DISCOVERED &&
            action != NfcAdapter.ACTION_TECH_DISCOVERED &&
            action != NfcAdapter.ACTION_NDEF_DISCOVERED
        ) return null

        val tag: Tag? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
        }
        return formatTagUid(tag)
    }

    fun enableReaderMode(activity: Activity, onTagUid: (String) -> Unit) {
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        if (!adapter.isEnabled) return
        val flags = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or
            NfcAdapter.FLAG_READER_NFC_V or
            NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
        try {
            adapter.enableReaderMode(
                activity,
                { tag ->
                    val uid = formatTagUid(tag) ?: return@enableReaderMode
                    activity.runOnUiThread { onTagUid(uid) }
                },
                flags,
                null
            )
        } catch (_: Exception) {
            // Safe fallback if NFC service is unavailable
        }
    }

    fun disableReaderMode(activity: Activity) {
        try {
            NfcAdapter.getDefaultAdapter(activity)?.disableReaderMode(activity)
        } catch (_: Exception) {
            // Ignore
        }
    }
}
