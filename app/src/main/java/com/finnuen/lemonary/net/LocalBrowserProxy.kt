package com.finnuen.lemonary.net

import java.io.BufferedInputStream
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.concurrent.Executors

/**
 * Loopback HTTP proxy used only by Lemonary's WebViews. It resolves target
 * hosts with [DnsResolver] and tunnels CONNECT/plain HTTP traffic; WebView
 * still performs TLS and certificate validation itself.
 */
class LocalBrowserProxy(private val resolver: DnsResolver) : Closeable {
  private val server = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
  val port: Int = server.localPort
  private val pool = Executors.newCachedThreadPool { runnable ->
    Thread(runnable, "lemonary-dns-proxy").apply { isDaemon = true }
  }
  @Volatile private var closed = false

  init {
    pool.execute {
      while (!closed) {
        try {
          val client = server.accept()
          pool.execute { handle(client) }
        } catch (_: Exception) {
          if (closed) break
        }
      }
    }
  }

  private fun handle(client: Socket) {
    var upstream: Socket? = null
    try {
      client.tcpNoDelay = true
      client.soTimeout = 20_000
      val input = BufferedInputStream(client.getInputStream())
      val output = client.getOutputStream()
      val head = readHeader(input)
      if (head == null) {
        runCatching { client.close() }
        return
      }
      val text = String(head, Charsets.ISO_8859_1)
      val lines = text.split("\r\n")
      val first = lines.firstOrNull().orEmpty().split(' ')
      if (first.size < 3) {
        runCatching { output.write(HTTP_BAD_REQUEST) }
        runCatching { output.flush() }
        runCatching { client.close() }
        return
      }
      val method = first[0]
      val target = first[1]
      if (method.equals("CONNECT", ignoreCase = true)) {
        val hostPort = parseHostPort(target, 443)
        if (hostPort == null) {
          runCatching { output.write(HTTP_BAD_GATEWAY) }
          runCatching { output.flush() }
          runCatching { client.close() }
          return
        }
        upstream = connectUpstream(hostPort.first, hostPort.second)
        if (upstream == null) {
          runCatching { output.write(HTTP_BAD_GATEWAY) }
          runCatching { output.flush() }
          runCatching { client.close() }
          return
        }
        output.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
        output.flush()
        client.soTimeout = 0
        tunnel(client, input, output, upstream)
      } else {
        val uri = runCatching { URI(target) }.getOrNull()
        val host = uri?.host ?: headerValue(lines, "Host")?.substringBefore(':')
        if (host.isNullOrBlank()) {
          runCatching { output.write(HTTP_BAD_REQUEST) }
          runCatching { output.flush() }
          runCatching { client.close() }
          return
        }
        val port = when {
          uri?.port != null && uri.port > 0 -> uri.port
          uri?.scheme.equals("https", ignoreCase = true) -> 443
          else -> 80
        }
        upstream = connectUpstream(host, port)
        if (upstream == null) {
          runCatching { output.write(HTTP_BAD_GATEWAY) }
          runCatching { output.flush() }
          runCatching { client.close() }
          return
        }
        val rawPath = uri?.rawPath?.takeIf { it.isNotEmpty() } ?: "/"
        val query = uri?.rawQuery?.let { "?$it" }.orEmpty()
        val forwarded = buildString {
          append(method).append(' ').append(rawPath).append(query).append(" HTTP/1.1\r\n")
          for (line in lines.drop(1)) {
            if (line.isBlank()) continue
            if (line.startsWith("Proxy-Connection:", ignoreCase = true)) continue
            if (line.startsWith("Proxy-Authorization:", ignoreCase = true)) continue
            append(line).append("\r\n")
          }
          append("\r\n")
        }
        val upstreamOut = upstream.getOutputStream()
        upstreamOut.write(forwarded.toByteArray(Charsets.ISO_8859_1))
        upstreamOut.flush()
        client.soTimeout = 0
        tunnel(client, input, output, upstream)
      }
    } catch (_: Exception) {
      runCatching { upstream?.close() }
      runCatching { client.close() }
    }
  }

  private fun tunnel(
    client: Socket,
    clientIn: InputStream,
    clientOut: OutputStream,
    upstream: Socket,
  ) {
    val upstreamIn = BufferedInputStream(upstream.getInputStream())
    val upstreamOut = upstream.getOutputStream()
    fun copy(source: InputStream, sink: OutputStream) {
      try {
        val buffer = ByteArray(16 * 1024)
        while (true) {
          val n = source.read(buffer)
          if (n < 0) break
          sink.write(buffer, 0, n)
          sink.flush()
        }
      } catch (_: Exception) {
      } finally {
        runCatching { upstream.close() }
        runCatching { client.close() }
      }
    }
    // Run one direction on the existing handler thread and only the other on
    // the pool: a page opening dozens of connections no longer costs three
    // threads per tunnel and stops the cached pool from ballooning.
    pool.execute { copy(upstreamIn, clientOut) }
    copy(clientIn, upstreamOut)
  }

  private fun connectUpstream(host: String, port: Int): Socket? {
    val addresses = try {
      resolver.resolve(host)
    } catch (_: Exception) {
      return null
    }
    for (address in addresses) {
      val socket = Socket()
      try {
        socket.tcpNoDelay = true
        socket.soTimeout = 0
        socket.connect(InetSocketAddress(address, port), 10_000)
        return socket
      } catch (_: Exception) {
        runCatching { socket.close() }
      }
    }
    return null
  }

  private fun readHeader(input: InputStream): ByteArray? {
    val out = java.io.ByteArrayOutputStream()
    var matched = 0
    val delimiter = byteArrayOf(13, 10, 13, 10)
    while (out.size() < 64 * 1024) {
      val b = input.read()
      if (b < 0) return null
      out.write(b)
      if (b.toByte() == delimiter[matched]) {
        matched++
        if (matched == delimiter.size) return out.toByteArray()
      } else {
        matched = if (b.toByte() == delimiter[0]) 1 else 0
      }
    }
    return null
  }

  private fun parseHostPort(value: String, defaultPort: Int): Pair<String, Int>? {
    if (value.startsWith("[")) {
      val end = value.indexOf(']')
      if (end <= 1) return null
      val host = value.substring(1, end)
      val port = value.substring(end + 1).removePrefix(":").toIntOrNull() ?: defaultPort
      return host to port
    }
    val colon = value.lastIndexOf(':')
    if (colon > 0 && value.indexOf(':') == colon) {
      val host = value.substring(0, colon)
      val port = value.substring(colon + 1).toIntOrNull() ?: defaultPort
      return host.takeIf { it.isNotBlank() }?.let { it to port }
    }
    return value.takeIf { it.isNotBlank() }?.let { it to defaultPort }
  }

  private fun headerValue(lines: List<String>, name: String): String? =
    lines.drop(1).firstOrNull { it.startsWith("$name:", ignoreCase = true) }
      ?.substringAfter(':')
      ?.trim()
      ?.takeIf { it.isNotEmpty() }

  override fun close() {
    closed = true
    runCatching { server.close() }
    pool.shutdownNow()
  }

  companion object {
    private val HTTP_BAD_REQUEST =
      "HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1)
    private val HTTP_BAD_GATEWAY =
      "HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1)
  }
}
