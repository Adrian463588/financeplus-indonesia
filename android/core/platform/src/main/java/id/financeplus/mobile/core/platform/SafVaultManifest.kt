package id.financeplus.mobile.core.platform

import java.security.MessageDigest

data class SafWorkspaceRecord(
    val id: String,
    val name: String,
    val mode: String,
    val backupFile: String,
    val sha256: String,
)

data class SafPreferencesSnapshot(
    val palette: String,
    val themeMode: String,
    val useDynamicColor: Boolean,
    val hideBalances: Boolean,
    val aiProcessingMode: String,
    val piiRedactionEnabled: Boolean,
    val receiptRetentionDays: Int,
    val cloudEndpointUrl: String,
    val showOpportunityCostNudges: Boolean,
) {
    companion object {
        fun fromPrefs(prefs: UserPreferences): SafPreferencesSnapshot = SafPreferencesSnapshot(
            palette = prefs.palette.name,
            themeMode = prefs.themeMode.name,
            useDynamicColor = prefs.useDynamicColor,
            hideBalances = prefs.hideBalances,
            aiProcessingMode = prefs.aiProcessingMode.name,
            piiRedactionEnabled = prefs.piiRedactionEnabled,
            receiptRetentionDays = prefs.receiptRetentionDays,
            cloudEndpointUrl = prefs.cloudEndpointUrl,
            showOpportunityCostNudges = prefs.showOpportunityCostNudges,
        )
    }
}

data class SafVaultManifest(
    val schemaVersion: Int = 1,
    val updatedAtEpochMs: Long,
    val passphraseProtected: Boolean,
    val activeWorkspaceId: String,
    val workspaces: List<SafWorkspaceRecord>,
    val preferences: SafPreferencesSnapshot,
)

fun computeSha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { "%02x".format(it) }
}

fun findStaleBackupFileNames(
    existingFileNames: Collection<String>,
    activeManifest: SafVaultManifest,
): List<String> {
    val activeFiles = activeManifest.workspaces.mapTo(mutableSetOf()) { it.backupFile }
    return existingFileNames.filter { name ->
        name.startsWith("workspace-") && name.endsWith(".fplusbak") && name !in activeFiles
    }.sorted()
}

fun encodeSafManifest(manifest: SafVaultManifest): String = buildString {
    append("{\n")
    append("  \"schemaVersion\": ").append(manifest.schemaVersion).append(",\n")
    append("  \"updatedAtEpochMs\": ").append(manifest.updatedAtEpochMs).append(",\n")
    append("  \"passphraseProtected\": ").append(manifest.passphraseProtected).append(",\n")
    append("  \"activeWorkspaceId\": ").append(jsonQuote(manifest.activeWorkspaceId)).append(",\n")
    append("  \"workspaces\": [\n")
    manifest.workspaces.forEachIndexed { idx, ws ->
        append("    {\n")
        append("      \"id\": ").append(jsonQuote(ws.id)).append(",\n")
        append("      \"name\": ").append(jsonQuote(ws.name)).append(",\n")
        append("      \"mode\": ").append(jsonQuote(ws.mode)).append(",\n")
        append("      \"backupFile\": ").append(jsonQuote(ws.backupFile)).append(",\n")
        append("      \"sha256\": ").append(jsonQuote(ws.sha256)).append("\n")
        append("    }")
        if (idx < manifest.workspaces.lastIndex) append(",")
        append("\n")
    }
    append("  ],\n")
    val p = manifest.preferences
    append("  \"preferences\": {\n")
    append("    \"palette\": ").append(jsonQuote(p.palette)).append(",\n")
    append("    \"themeMode\": ").append(jsonQuote(p.themeMode)).append(",\n")
    append("    \"useDynamicColor\": ").append(p.useDynamicColor).append(",\n")
    append("    \"hideBalances\": ").append(p.hideBalances).append(",\n")
    append("    \"aiProcessingMode\": ").append(jsonQuote(p.aiProcessingMode)).append(",\n")
    append("    \"piiRedactionEnabled\": ").append(p.piiRedactionEnabled).append(",\n")
    append("    \"receiptRetentionDays\": ").append(p.receiptRetentionDays).append(",\n")
    append("    \"cloudEndpointUrl\": ").append(jsonQuote(p.cloudEndpointUrl)).append(",\n")
    append("    \"showOpportunityCostNudges\": ").append(p.showOpportunityCostNudges).append("\n")
    append("  }\n")
    append("}\n")
}

@Suppress("UNCHECKED_CAST")
fun decodeSafManifest(raw: String): SafVaultManifest? {
    val root = runCatching { MiniJsonParser(raw).parseValue() }.getOrNull() as? Map<String, Any?> ?: return null
    val schemaVersion = (root["schemaVersion"] as? Long)?.toInt() ?: return null
    if (schemaVersion != 1) return null
    val updatedAtEpochMs = root["updatedAtEpochMs"] as? Long ?: return null
    val passphraseProtected = root["passphraseProtected"] as? Boolean ?: return null
    val activeWorkspaceId = root["activeWorkspaceId"] as? String ?: ""
    val rawWorkspaces = root["workspaces"] as? List<*> ?: return null
    val workspaces = rawWorkspaces.mapNotNull { item ->
        val m = item as? Map<String, Any?> ?: return@mapNotNull null
        val id = m["id"] as? String ?: return@mapNotNull null
        val name = m["name"] as? String ?: return@mapNotNull null
        val mode = m["mode"] as? String ?: return@mapNotNull null
        val backupFile = m["backupFile"] as? String ?: return@mapNotNull null
        val sha256 = m["sha256"] as? String ?: return@mapNotNull null
        if (id.isBlank() || backupFile.isBlank() || sha256.isBlank()) return@mapNotNull null
        SafWorkspaceRecord(id = id, name = name, mode = mode, backupFile = backupFile, sha256 = sha256)
    }
    if (workspaces.size != rawWorkspaces.size) return null

    val prefsMap = root["preferences"] as? Map<String, Any?> ?: return null
    val prefs = SafPreferencesSnapshot(
        palette = prefsMap["palette"] as? String ?: "EMERALD",
        themeMode = prefsMap["themeMode"] as? String ?: "SYSTEM",
        useDynamicColor = prefsMap["useDynamicColor"] as? Boolean ?: false,
        hideBalances = prefsMap["hideBalances"] as? Boolean ?: false,
        aiProcessingMode = prefsMap["aiProcessingMode"] as? String ?: "ON_DEVICE_ONLY",
        piiRedactionEnabled = prefsMap["piiRedactionEnabled"] as? Boolean ?: true,
        receiptRetentionDays = (prefsMap["receiptRetentionDays"] as? Long)?.toInt()?.coerceIn(30, 3650) ?: 90,
        cloudEndpointUrl = prefsMap["cloudEndpointUrl"] as? String ?: "",
        showOpportunityCostNudges = prefsMap["showOpportunityCostNudges"] as? Boolean ?: true,
    )

    return SafVaultManifest(
        schemaVersion = schemaVersion,
        updatedAtEpochMs = updatedAtEpochMs,
        passphraseProtected = passphraseProtected,
        activeWorkspaceId = activeWorkspaceId,
        workspaces = workspaces,
        preferences = prefs,
    )
}

private fun jsonQuote(value: String): String = buildString(value.length + 2) {
    append('"')
    for (ch in value) {
        when (ch) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\b' -> append("\\b")
            '\u000C' -> append("\\f")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (ch.code < 0x20) {
                append("\\u").append(ch.code.toString(16).padStart(4, '0'))
            } else {
                append(ch)
            }
        }
    }
    append('"')
}

private class MiniJsonParser(private val input: String) {
    private var pos = 0

    fun parseValue(): Any? {
        skipWhitespace()
        val value = parseAny()
        skipWhitespace()
        require(pos == input.length) { "Trailing JSON characters at $pos" }
        return value
    }

    private fun parseAny(): Any? {
        skipWhitespace()
        require(pos < input.length) { "Unexpected end of JSON" }
        return when (val ch = input[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> parseLiteral("true", true)
            'f' -> parseLiteral("false", false)
            'n' -> parseLiteral("null", null)
            '-', in '0'..'9' -> parseLong()
            else -> throw IllegalArgumentException("Unexpected character '$ch' at $pos")
        }
    }

    private fun parseObject(): Map<String, Any?> {
        expect('{')
        skipWhitespace()
        val map = LinkedHashMap<String, Any?>()
        if (peek() == '}') {
            pos++
            return map
        }
        while (true) {
            skipWhitespace()
            val key = parseString()
            skipWhitespace()
            expect(':')
            val value = parseAny()
            map[key] = value
            skipWhitespace()
            when (peek()) {
                ',' -> pos++
                '}' -> {
                    pos++
                    return map
                }
                else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
            }
        }
    }

    private fun parseArray(): List<Any?> {
        expect('[')
        skipWhitespace()
        val list = mutableListOf<Any?>()
        if (peek() == ']') {
            pos++
            return list
        }
        while (true) {
            list.add(parseAny())
            skipWhitespace()
            when (peek()) {
                ',' -> pos++
                ']' -> {
                    pos++
                    return list
                }
                else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
            }
        }
    }

    private fun parseString(): String {
        expect('"')
        val sb = StringBuilder()
        while (pos < input.length) {
            val ch = input[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    require(pos < input.length) { "Unterminated escape" }
                    when (val esc = input[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            require(pos + 4 <= input.length) { "Invalid unicode escape" }
                            val hex = input.substring(pos, pos + 4)
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                    }
                }
                else -> {
                    require(ch.code >= 0x20) { "Unescaped control char in string" }
                    sb.append(ch)
                }
            }
        }
        throw IllegalArgumentException("Unterminated string")
    }

    private fun parseLong(): Long {
        val start = pos
        if (peek() == '-') pos++
        require(pos < input.length && input[pos].isDigit()) { "Invalid number at $pos" }
        while (pos < input.length && input[pos].isDigit()) pos++
        return input.substring(start, pos).toLong()
    }

    private fun parseLiteral(literal: String, result: Any?): Any? {
        require(input.startsWith(literal, pos)) { "Expected '$literal' at $pos" }
        pos += literal.length
        return result
    }

    private fun skipWhitespace() {
        while (pos < input.length && (input[pos] == ' ' || input[pos] == '\n' || input[pos] == '\r' || input[pos] == '\t')) {
            pos++
        }
    }

    private fun expect(ch: Char) {
        require(pos < input.length && input[pos] == ch) { "Expected '$ch' at $pos" }
        pos++
    }

    private fun peek(): Char = if (pos < input.length) input[pos] else '\u0000'
}
