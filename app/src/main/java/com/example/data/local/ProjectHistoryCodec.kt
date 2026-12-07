package com.example.data.local

data class ProjectHistoryEntry(
  val timestampMs: Long,
  val action: String,
  val detail: String,
)

/**
 * Serialisasi ringan riwayat sinkronisasi & perbaikan proyek ke kolom JSON Room
 * menggunakan parser/encoder Kotlin murni agar berjalan konsisten di Android maupun JVM unit test.
 */
object ProjectHistoryCodec {
  private const val MAX_ENTRIES = 50

  fun parse(json: String?): List<ProjectHistoryEntry> {
    if (json.isNullOrBlank()) return emptyList()
    return runCatching {
      val trimmed = json.trim()
      if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) return emptyList()
      val objects = splitTopLevelObjects(trimmed.substring(1, trimmed.length - 1))
      objects.mapNotNull { objStr -> parseObject(objStr) }
    }.getOrDefault(emptyList())
  }

  fun append(
    existingJson: String?,
    action: String,
    detail: String,
    timestampMs: Long = System.currentTimeMillis(),
  ): String {
    val current = parse(existingJson).toMutableList()
    current.add(0, ProjectHistoryEntry(timestampMs = timestampMs, action = action, detail = detail))
    return encode(current.take(MAX_ENTRIES))
  }

  fun encode(entries: List<ProjectHistoryEntry>): String {
    val sb = StringBuilder()
    sb.append('[')
    val limited = entries.take(MAX_ENTRIES)
    limited.forEachIndexed { index, entry ->
      if (index > 0) sb.append(',')
      sb.append('{')
      sb.append("\"ts\":").append(entry.timestampMs).append(',')
      sb.append("\"action\":\"").append(escapeJson(entry.action)).append("\",")
      sb.append("\"detail\":\"").append(escapeJson(entry.detail)).append('"')
      sb.append('}')
    }
    sb.append(']')
    return sb.toString()
  }

  private fun escapeJson(value: String): String {
    val sb = StringBuilder(value.length + 8)
    for (ch in value) {
      when (ch) {
        '\\' -> sb.append("\\\\")
        '"' -> sb.append("\\\"")
        '\n' -> sb.append("\\n")
        '\r' -> sb.append("\\r")
        '\t' -> sb.append("\\t")
        else -> {
          if (ch.code < 0x20) {
            sb.append(String.format(java.util.Locale.US, "\\u%04x", ch.code))
          } else {
            sb.append(ch)
          }
        }
      }
    }
    return sb.toString()
  }

  private fun splitTopLevelObjects(body: String): List<String> {
    val out = mutableListOf<String>()
    var inString = false
    var escaped = false
    var depth = 0
    var start = -1

    for (i in body.indices) {
      val ch = body[i]
      if (escaped) {
        escaped = false
        continue
      }
      if (inString) {
        if (ch == '\\') escaped = true
        else if (ch == '"') inString = false
        continue
      }
      when (ch) {
        '"' -> inString = true
        '{' -> {
          if (depth == 0) start = i
          depth++
        }
        '}' -> {
          depth--
          if (depth == 0 && start >= 0) {
            out.add(body.substring(start, i + 1))
            start = -1
          }
        }
      }
    }
    return out
  }

  private fun parseObject(obj: String): ProjectHistoryEntry? {
    var ts = 0L
    var action = ""
    var detail = ""

    var i = 0
    val n = obj.length
    while (i < n) {
      if (obj[i] == '"') {
        val (key, afterKey) = readJsonString(obj, i)
        var j = afterKey
        while (j < n && obj[j].isWhitespace()) j++
        if (j < n && obj[j] == ':') {
          j++
          while (j < n && obj[j].isWhitespace()) j++
          if (j < n && obj[j] == '"') {
            val (strVal, afterVal) = readJsonString(obj, j)
            when (key) {
              "action" -> action = strVal
              "detail" -> detail = strVal
            }
            i = afterVal
            continue
          } else {
            val numStart = j
            while (j < n && (obj[j].isDigit() || obj[j] == '-')) j++
            if (key == "ts" && j > numStart) {
              ts = obj.substring(numStart, j).toLongOrNull() ?: 0L
            }
            i = j
            continue
          }
        }
        i = afterKey
      } else {
        i++
      }
    }
    return if (action.isEmpty() && detail.isEmpty() && ts == 0L) null
    else ProjectHistoryEntry(timestampMs = ts, action = action, detail = detail)
  }

  private fun readJsonString(input: String, quoteIndex: Int): Pair<String, Int> {
    val sb = StringBuilder()
    var i = quoteIndex + 1
    val n = input.length
    while (i < n) {
      val ch = input[i]
      if (ch == '"') {
        return sb.toString() to (i + 1)
      }
      if (ch == '\\' && i + 1 < n) {
        val next = input[i + 1]
        when (next) {
          '"' -> sb.append('"')
          '\\' -> sb.append('\\')
          '/' -> sb.append('/')
          'n' -> sb.append('\n')
          'r' -> sb.append('\r')
          't' -> sb.append('\t')
          'u' -> {
            if (i + 5 < n) {
              val hex = input.substring(i + 2, i + 6).toIntOrNull(16)
              if (hex != null) sb.append(hex.toChar())
              i += 4
            }
          }
          else -> sb.append(next)
        }
        i += 2
      } else {
        sb.append(ch)
        i++
      }
    }
    return sb.toString() to n
  }
}
