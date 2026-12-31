package com.finnuen.lemonary.net

import com.finnuen.lemonary.data.DnsSettings
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ThreadLocalRandom

/**
 * Resolves browser hosts through the selected DNS option. Google and
 * Cloudflare use DNS-over-HTTPS with a direct UDP fallback; a custom value can
 * be a plain resolver IP/hostname (UDP with TCP fallback) or an https DoH URL.
 */
class DnsResolver(selection: String) {
  private sealed interface Upstream {
    data class Doh(val endpoint: String, val fallbackIp: String? = null) : Upstream
    data class Plain(val server: String) : Upstream
  }

  private data class CacheEntry(val addresses: List<InetAddress>, val expiresAt: Long)

  private val upstream: Upstream = when {
    selection == DnsSettings.GOOGLE -> Upstream.Doh("https://dns.google/dns-query", "8.8.8.8")
    selection == DnsSettings.CLOUDFLARE -> Upstream.Doh("https://cloudflare-dns.com/dns-query", "1.1.1.1")
    else -> {
      val custom = DnsSettings.customServer(selection)
        ?: throw IllegalArgumentException("Unknown DNS selection")
      if (custom.startsWith("https://", ignoreCase = true)) Upstream.Doh(custom)
      else Upstream.Plain(custom)
    }
  }
  private val cache = ConcurrentHashMap<String, CacheEntry>()

  @Throws(UnknownHostException::class)
  fun resolve(host: String): List<InetAddress> {
    val clean = host.trim().trim('[', ']').trimEnd('.')
    if (clean.isEmpty()) throw UnknownHostException(host)
    parseLiteral(clean)?.let { return listOf(it) }
    val key = clean.lowercase()
    val now = System.currentTimeMillis()
    cache[key]?.let { entry ->
      if (entry.expiresAt > now && entry.addresses.isNotEmpty()) return entry.addresses
    }
    val found = LinkedHashSet<InetAddress>()
    var ttl = Int.MAX_VALUE
    // Prefer IPv4: one DNS round-trip is enough for most sites, and AAAA is
    // queried only when no IPv4 address came back. This halves the latency of
    // opening a new site through DoH.
    val a = queryType(clean, DnsWire.TYPE_A)
    if (a != null && a.addresses.isNotEmpty()) {
      found += a.addresses
      if (a.ttl in 0 until ttl) ttl = a.ttl
    } else {
      val aaaa = queryType(clean, DnsWire.TYPE_AAAA)
      if (aaaa != null && aaaa.addresses.isNotEmpty()) {
        found += aaaa.addresses
        if (aaaa.ttl in 0 until ttl) ttl = aaaa.ttl
      }
    }
    if (found.isEmpty()) {
      cache[key] = CacheEntry(emptyList(), now + 15_000L)
      throw UnknownHostException(clean)
    }
    val addresses = found.toList().sortedBy { it.address.size }
    val cacheSeconds = if (ttl == Int.MAX_VALUE) 60 else ttl.coerceIn(30, 3600)
    cache[key] = CacheEntry(addresses, now + cacheSeconds * 1000L)
    return addresses
  }

  private fun parseLiteral(value: String): InetAddress? {
    val looksV4 = value.count { it == '.' } == 3 && value.all { it.isDigit() || it == '.' }
    val looksV6 = value.contains(':') && value.all {
      it.isDigit() || it.lowercaseChar() in 'a'..'f' || it == ':' || it == '.' || it == '%'
    }
    if (!looksV4 && !looksV6) return null
    return runCatching { InetAddress.getByName(value) }.getOrNull()
  }

  private fun queryType(host: String, type: Int): DnsWire.Answer? {
    val id = ThreadLocalRandom.current().nextInt(0x10000)
    val query = runCatching { DnsWire.buildQuery(host, type, id) }.getOrNull() ?: return null
    return when (val up = upstream) {
      is Upstream.Doh -> {
        val answer = queryDoh(up.endpoint, query, id)
        if (answer != null) answer
        else up.fallbackIp?.let { queryPlain(it, query, id) }
      }
      is Upstream.Plain -> queryPlain(up.server, query, id)
    }
  }

  private fun queryDoh(endpoint: String, query: ByteArray, id: Int): DnsWire.Answer? {
    var connection: HttpURLConnection? = null
    return try {
      connection = URL(endpoint).openConnection() as HttpURLConnection
      connection.connectTimeout = 5000
      connection.readTimeout = 5000
      connection.requestMethod = "POST"
      connection.doOutput = true
      connection.setRequestProperty("Content-Type", "application/dns-message")
      connection.setRequestProperty("Accept", "application/dns-message")
      connection.outputStream.use { it.write(query) }
      if (connection.responseCode !in 200..299) return null
      val body = connection.inputStream.use { it.readBytes() }
      DnsWire.parseResponse(body, id)
    } catch (_: Exception) {
      null
    } finally {
      runCatching { connection?.disconnect() }
    }
  }

  private fun queryPlain(server: String, query: ByteArray, id: Int): DnsWire.Answer? {
    val address = resolveServer(server) ?: return null
    val udpAnswer = queryUdp(address, 53, query, id)
    if (udpAnswer != null && !udpAnswer.truncated) return udpAnswer
    val tcpAnswer = queryTcp(address, 53, query, id)
    return tcpAnswer ?: udpAnswer
  }

  private fun resolveServer(server: String): InetAddress? {
    parseLiteral(server)?.let { return it }
    return runCatching { InetAddress.getByName(server) }.getOrNull()
  }

  private fun queryUdp(address: InetAddress, port: Int, query: ByteArray, id: Int): DnsWire.Answer? {
    var socket: DatagramSocket? = null
    return try {
      socket = DatagramSocket()
      socket.soTimeout = 4000
      val packet = DatagramPacket(query, query.size, address, port)
      socket.send(packet)
      val buffer = ByteArray(4096)
      val response = DatagramPacket(buffer, buffer.size)
      socket.receive(response)
      DnsWire.parseResponse(buffer.copyOf(response.length), id)
    } catch (_: Exception) {
      null
    } finally {
      runCatching { socket?.close() }
    }
  }

  private fun queryTcp(address: InetAddress, port: Int, query: ByteArray, id: Int): DnsWire.Answer? {
    var socket: Socket? = null
    return try {
      socket = Socket()
      socket.connect(InetSocketAddress(address, port), 4000)
      socket.soTimeout = 4000
      val out = socket.getOutputStream()
      out.write((query.size shr 8) and 0xFF)
      out.write(query.size and 0xFF)
      out.write(query)
      out.flush()
      val input = socket.getInputStream()
      val b1 = input.read()
      if (b1 < 0) return null
      val b2 = input.read()
      if (b2 < 0) return null
      val len = (b1 shl 8) or b2
      if (len <= 0 || len > 65535) return null
      val buffer = ByteArray(len)
      var read = 0
      while (read < len) {
        val n = input.read(buffer, read, len - read)
        if (n <= 0) break
        read += n
      }
      if (read != len) return null
      DnsWire.parseResponse(buffer, id)
    } catch (_: Exception) {
      null
    } finally {
      runCatching { socket?.close() }
    }
  }
}
