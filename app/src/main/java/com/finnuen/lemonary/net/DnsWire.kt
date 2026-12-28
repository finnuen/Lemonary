package com.finnuen.lemonary.net

import java.io.ByteArrayOutputStream
import java.net.InetAddress

/** Pure DNS wire-format query encoder and A/AAAA answer parser. */
object DnsWire {
  const val TYPE_A = 1
  const val TYPE_AAAA = 28

  data class Answer(
    val addresses: List<InetAddress>,
    val ttl: Int,
    val truncated: Boolean,
  )

  fun buildQuery(host: String, type: Int, id: Int): ByteArray {
    val out = ByteArrayOutputStream()
    fun u16(value: Int) {
      out.write((value shr 8) and 0xFF)
      out.write(value and 0xFF)
    }
    u16(id and 0xFFFF)
    u16(0x0100) // RD
    u16(1) // QDCOUNT
    u16(0)
    u16(0)
    u16(0)
    val clean = host.trim().trimEnd('.').lowercase()
    for (label in clean.split('.')) {
      val bytes = label.toByteArray(Charsets.UTF_8)
      if (bytes.isEmpty() || bytes.size > 63) {
        throw IllegalArgumentException("Invalid DNS label")
      }
      out.write(bytes.size)
      out.write(bytes)
    }
    out.write(0)
    u16(type)
    u16(1) // IN
    return out.toByteArray()
  }

  fun parseResponse(data: ByteArray, expectedId: Int): Answer? {
    if (data.size < 12) return null
    val id = u16(data, 0)
    if (id != (expectedId and 0xFFFF)) return null
    val flags = u16(data, 2)
    if (flags and 0x8000 == 0) return null
    val truncated = flags and 0x0200 != 0
    val rcode = flags and 0x000F
    if (rcode != 0) return Answer(emptyList(), 0, truncated)
    val qdCount = u16(data, 4)
    val anCount = u16(data, 6)
    var pos = 12
    repeat(qdCount) {
      pos = skipName(data, pos) ?: return null
      if (pos + 4 > data.size) return null
      pos += 4
    }
    val addresses = ArrayList<InetAddress>()
    var minTtl = Int.MAX_VALUE
    repeat(anCount) {
      pos = skipName(data, pos) ?: return null
      if (pos + 10 > data.size) return null
      val type = u16(data, pos)
      val klass = u16(data, pos + 2)
      val ttl = u32(data, pos + 4)
      val rdLength = u16(data, pos + 8)
      pos += 10
      if (pos + rdLength > data.size) return null
      if (klass == 1 && (type == TYPE_A || type == TYPE_AAAA)) {
        val expected = if (type == TYPE_A) 4 else 16
        if (rdLength == expected) {
          val raw = data.copyOfRange(pos, pos + rdLength)
          runCatching { InetAddress.getByAddress(raw) }.getOrNull()?.let {
            addresses += it
            if (ttl in 0 until minTtl) minTtl = ttl
          }
        }
      }
      pos += rdLength
    }
    return Answer(
      addresses = addresses,
      ttl = if (minTtl == Int.MAX_VALUE) 0 else minTtl,
      truncated = truncated,
    )
  }

  private fun u16(data: ByteArray, offset: Int): Int =
    ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)

  private fun u32(data: ByteArray, offset: Int): Int =
    ((data[offset].toInt() and 0xFF) shl 24) or
      ((data[offset + 1].toInt() and 0xFF) shl 16) or
      ((data[offset + 2].toInt() and 0xFF) shl 8) or
      (data[offset + 3].toInt() and 0xFF)

  private fun skipName(data: ByteArray, start: Int): Int? {
    var pos = start
    var guard = 0
    while (pos < data.size && guard < 128) {
      guard++
      val len = data[pos].toInt() and 0xFF
      when {
        len == 0 -> return pos + 1
        len and 0xC0 == 0xC0 -> return if (pos + 2 <= data.size) pos + 2 else null
        len and 0xC0 != 0 -> return null
        else -> {
          pos += len + 1
          if (pos > data.size) return null
        }
      }
    }
    return null
  }
}
