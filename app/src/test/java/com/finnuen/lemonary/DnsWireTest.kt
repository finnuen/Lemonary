package com.finnuen.lemonary

import com.finnuen.lemonary.net.DnsWire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

class DnsWireTest {
  private fun u16(out: MutableList<Int>, value: Int) {
    out += (value shr 8) and 0xFF
    out += value and 0xFF
  }

  @Test
  fun buildsQueryForNameAndType() {
    val query = DnsWire.buildQuery("example.org", DnsWire.TYPE_A, 0x1234)
    assertEquals(0x12, query[0].toInt() and 0xFF)
    assertEquals(0x34, query[1].toInt() and 0xFF)
    assertEquals(1, query[2].toInt() and 0xFF)
    assertEquals(0, query[3].toInt() and 0xFF)
    assertEquals(7, query[12].toInt() and 0xFF)
    assertEquals('e'.code, query[13].toInt())
    assertNotNull(query.last())
    assertEquals(DnsWire.TYPE_A, query[query.lastIndex - 2].toInt() and 0xFF)
  }

  @Test
  fun parsesIpv4AnswerWithCompressedName() {
    val out = mutableListOf<Int>()
    u16(out, 0x1234)
    u16(out, 0x8180)
    u16(out, 1)
    u16(out, 1)
    u16(out, 0)
    u16(out, 0)
    // question: example.org A IN
    for (label in listOf("example", "org")) {
      out += label.length
      label.forEach { out += it.code }
    }
    out += 0
    u16(out, DnsWire.TYPE_A)
    u16(out, 1)
    // answer: pointer to offset 12, A, IN, ttl 300, 4 bytes
    u16(out, 0xC00C)
    u16(out, DnsWire.TYPE_A)
    u16(out, 1)
    out += 0; out += 0; out += 0x01; out += 0x2C
    u16(out, 4)
    out += 93; out += 184; out += 216; out += 34
    val bytes = out.map { it.toByte() }.toByteArray()
    val answer = DnsWire.parseResponse(bytes, 0x1234)
    assertNotNull(answer)
    assertEquals(300, answer!!.ttl)
    assertFalse(answer.truncated)
    assertEquals(1, answer.addresses.size)
    assertEquals("93.184.216.34", answer.addresses.single().hostAddress)
  }

  @Test
  fun rejectsMismatchedIdAndReadsErrorRcode() {
    val out = mutableListOf<Int>()
    u16(out, 0x0042)
    u16(out, 0x8183)
    u16(out, 0)
    u16(out, 0)
    u16(out, 0)
    u16(out, 0)
    val bytes = out.map { it.toByte() }.toByteArray()
    assertEquals(null, DnsWire.parseResponse(bytes, 0x1234))
    val answer = DnsWire.parseResponse(bytes, 0x0042)
    assertNotNull(answer)
    assertEquals(0, answer!!.addresses.size)
  }
}
