package com.hackerdeck.core.network

import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * Guards requests to arbitrary article hosts (metadata, reader mode, images) against reaching the
 * device's own network: loopback, private ranges, link-local, CGNAT, multicast, ULA.
 * Checked twice: at DNS resolution and on the actual connected socket address (covers IP-literal
 * URLs and every redirect hop, since each hop opens its own connection).
 */
object AddressGuard {
    fun isPublic(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress || addr.isMulticastAddress
        ) return false
        val b = addr.address.map { it.toInt() and 0xFF }
        return when (addr) {
            is Inet4Address -> !(
                b[0] == 0 || b[0] >= 224 ||
                    (b[0] == 100 && b[1] in 64..127) || // CGNAT
                    (b[0] == 192 && b[1] == 0 && b[2] == 0) ||
                    (b[0] == 198 && b[1] in 18..19)
                )
            is Inet6Address -> !(
                (b[0] and 0xFE) == 0xFC || // fc00::/7 unique local
                    isMappedNonPublicV4(b)
                )
            else -> false
        }
    }

    private fun isMappedNonPublicV4(b: List<Int>): Boolean {
        val mapped = (0 until 10).all { b[it] == 0 } && b[10] == 0xFF && b[11] == 0xFF
        return mapped && !isPublic(InetAddress.getByAddress(b.subList(12, 16).map { it.toByte() }.toByteArray()))
    }
}

object PublicOnlyDns : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val all = Dns.SYSTEM.lookup(hostname)
        // Reject the whole host if any record is private, so a mixed answer can't be used to pivot.
        if (all.isEmpty() || !all.all(AddressGuard::isPublic)) throw UnknownHostException("Blocked destination: $hostname")
        return all
    }
}

private object ConnectedAddressGuard : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val addr = chain.connection()?.route()?.socketAddress?.address
        if (addr != null && !AddressGuard.isPublic(addr)) throw IOException("Blocked destination")
        return chain.proceed(chain.request())
    }
}

/** Client for third-party article hosts: no cookies (OkHttp default), short timeouts, address guard. */
fun OkHttpClient.externalContentClient(): OkHttpClient = newBuilder()
    .dns(PublicOnlyDns)
    .addNetworkInterceptor(ConnectedAddressGuard)
    .addInterceptor { chain ->
        chain.proceed(
            chain.request().newBuilder()
                .header("User-Agent", "Mozilla/5.0 (Linux; Android) HackerDeck/1.0")
                .header("Accept", "text/html,application/xhtml+xml,image/*;q=0.8")
                .build()
        )
    }
    .connectTimeout(4, TimeUnit.SECONDS)
    .readTimeout(5, TimeUnit.SECONDS)
    .callTimeout(10, TimeUnit.SECONDS)
    .build()

/** Reads at most [maxBytes] of an HTML response; null for non-HTML, errors or access restrictions (401/403/451…). */
fun Response.limitedHtml(maxBytes: Long): String? = use {
    if (!isSuccessful) return null
    val body = body ?: return null
    val type = body.contentType()
    if (type != null && type.subtype !in setOf("html", "xhtml+xml")) return null
    val source = body.source()
    source.request(maxBytes)
    val bytes = source.buffer.readByteArray(minOf(source.buffer.size, maxBytes))
    String(bytes, type?.charset() ?: Charsets.UTF_8)
}

// Cleartext HTTP is disabled app-wide (targetSdk default): plain-HTTP article sites simply get no preview.
