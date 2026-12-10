package com.example.sicrcb

import com.example.sicrcb.data.remote.FallbackIpv4Dns
import com.example.sicrcb.data.remote.RetrofitClient
import com.example.sicrcb.data.remote.priorizarIpv4
import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

class RetrofitClientTest {

    private val ipv4A: InetAddress = InetAddress.getByAddress("sicrcb.dpdns.org", byteArrayOf(104, 21, 10, 1))
    private val ipv4B: InetAddress = InetAddress.getByAddress("sicrcb.dpdns.org", byteArrayOf(104, 21, 10, 2))
    private val ipv6A: InetAddress = InetAddress.getByAddress(
        "sicrcb.dpdns.org",
        byteArrayOf(0x26, 0x06, 0x47, 0x00, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1)
    )

    private fun fakeDns(block: (String) -> List<InetAddress>): Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> = block(hostname)
    }

    @Test
    fun baseUrlYServerRootUrlApuntanAProduccion() {
        assertEquals("https://sicrcb.dpdns.org/api/", RetrofitClient.BASE_URL)
        assertEquals("https://sicrcb.dpdns.org", RetrofitClient.getServerRootUrl())
    }

    @Test
    fun priorizarIpv4ColocaDireccionesIpv4AntesDeIpv6() {
        val ordenadas = priorizarIpv4(listOf(ipv6A, ipv4A, ipv4B))
        assertEquals(listOf(ipv4A, ipv4B, ipv6A), ordenadas)
    }

    @Test
    fun sicrcbHostResuelvePrimeroViaDohSinInvocarSystemDns() {
        var systemInvocado = false
        val dns = FallbackIpv4Dns(
            primaryDohDnsProvider = { fakeDns { listOf(ipv6A, ipv4A) } },
            systemDns = fakeDns {
                systemInvocado = true
                listOf(ipv4B)
            }
        )

        val result = dns.lookup("sicrcb.dpdns.org")

        assertFalse(systemInvocado)
        assertEquals(listOf(ipv4A, ipv6A), result)
    }

    @Test
    fun sicrcbHostHaceFallbackASystemDnsCuandoDohFallaODevuelveVacio() {
        var systemUsadoPorExcepcion = false
        val dnsTrasExcepcion = FallbackIpv4Dns(
            primaryDohDnsProvider = { fakeDns { throw UnknownHostException("DoH unreachable") } },
            systemDns = fakeDns {
                systemUsadoPorExcepcion = true
                listOf(ipv6A, ipv4B)
            }
        )

        val res1 = dnsTrasExcepcion.lookup("sicrcb.dpdns.org")
        assertTrue(systemUsadoPorExcepcion)
        assertEquals(listOf(ipv4B, ipv6A), res1)

        var systemUsadoPorVacio = false
        val dnsTrasVacio = FallbackIpv4Dns(
            primaryDohDnsProvider = { fakeDns { emptyList() } },
            systemDns = fakeDns {
                systemUsadoPorVacio = true
                listOf(ipv4A)
            }
        )

        val res2 = dnsTrasVacio.lookup("sicrcb.dpdns.org")
        assertTrue(systemUsadoPorVacio)
        assertEquals(listOf(ipv4A), res2)
    }

    @Test
    fun otrosDominiosUsanSystemDnsPrimeroConFallbackADoh() {
        var dohInvocado = false
        val dns = FallbackIpv4Dns(
            primaryDohDnsProvider = {
                dohInvocado = true
                fakeDns { listOf(ipv4B) }
            },
            systemDns = fakeDns { listOf(ipv6A, ipv4A) }
        )

        val result = dns.lookup("ejemplo.org")

        assertFalse(dohInvocado)
        assertEquals(listOf(ipv4A, ipv6A), result)
    }

    @Test(expected = UnknownHostException::class)
    fun fallbackIpv4DnsLanzaUnknownHostSiAmbosFallan() {
        val dns = FallbackIpv4Dns(
            primaryDohDnsProvider = { fakeDns { throw UnknownHostException("DoH failed") } },
            systemDns = fakeDns { emptyList() }
        )

        dns.lookup("sicrcb.dpdns.org")
    }
}
