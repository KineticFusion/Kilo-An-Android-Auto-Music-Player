package com.example.kilo.playback.engine

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedDeque

/**
 * Redacted in-memory diagnostic ring buffer for KILO v3.9.0.
 * Strictly strips sensitive values (sp_dc, cookies, PO tokens, signed query strings)
 * before storing or copying via the "Copy Diagnostic Log" button.
 */
object KiloDiagnosticBuffer {
    private const val MAX_ENTRIES = 250
    private val entries = ConcurrentLinkedDeque<String>()
    private val tsFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    }

    private val redactRegex = Regex(
        """(sp_dc|SAPISID|__Secure-[^=;|]+|poToken|pot|signature|sig|lsig|token|key|pass|auth|cookie)=([^&\s;|,"']+)""",
        RegexOption.IGNORE_CASE
    )
    private val urlQueryRegex = Regex("""(https?://[^\s?"']+)\?[^\s"']+""")

    fun redact(raw: String): String {
        val noParams = urlQueryRegex.replace(raw) { "${it.groupValues[1]}?[REDACTED]" }
        return redactRegex.replace(noParams) { "${it.groupValues[1]}=[REDACTED]" }
    }

    fun record(category: String, message: String) {
        val ts = tsFmt.get()?.format(Date()) ?: "00:00:00.000"
        entries.addLast("[$ts] [$category] ${redact(message)}")
        while (entries.size > MAX_ENTRIES) {
            entries.pollFirst()
        }
    }

    fun dump(context: Context): String {
        val header = buildString {
            appendLine("KILO v3.9.0 Diagnostic Log (Redacted)")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine("Entries: ${entries.size}")
            appendLine("---")
        }
        return header + entries.joinToString("\n")
    }

    fun copyToClipboard(context: Context): Int {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return 0
        val text = dump(context)
        cm.setPrimaryClip(ClipData.newPlainText("KILO Diagnostic Log", text))
        return entries.size
    }

    fun clear() {
        entries.clear()
    }
}
