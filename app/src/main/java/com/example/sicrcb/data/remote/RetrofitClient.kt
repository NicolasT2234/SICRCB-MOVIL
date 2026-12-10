package com.example.sicrcb.data.remote

import android.content.Context
import com.example.sicrcb.BuildConfig
import com.example.sicrcb.data.local.TokenManager
import com.example.sicrcb.data.session.SessionEventBus
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.dnsoverhttps.DnsOverHttps
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

internal fun priorizarIpv4(direcciones: List<InetAddress>): List<InetAddress> {
    return direcciones.sortedBy { if (it is Inet4Address) 0 else 1 }
}

internal class FallbackIpv4Dns(
    private val primaryDohDnsProvider: () -> Dns,
    private val systemDns: Dns = Dns.SYSTEM,
    private val dohFirstHost: String = "sicrcb.dpdns.org"
) : Dns {

    private fun lookupSafe(resolver: () -> List<InetAddress>): List<InetAddress> {
        return try {
            resolver()
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Throws(UnknownHostException::class)
    override fun lookup(hostname: String): List<InetAddress> {
        val esHostDohPrimero = hostname.equals(dohFirstHost, ignoreCase = true)
        val primario = if (esHostDohPrimero) {
            lookupSafe { primaryDohDnsProvider().lookup(hostname) }
        } else {
            lookupSafe { systemDns.lookup(hostname) }
        }
        if (primario.isNotEmpty()) {
            return priorizarIpv4(primario)
        }

        val secundario = if (esHostDohPrimero) {
            lookupSafe { systemDns.lookup(hostname) }
        } else {
            lookupSafe { primaryDohDnsProvider().lookup(hostname) }
        }
        if (secundario.isEmpty()) {
            throw UnknownHostException("No se pudo resolver $hostname")
        }
        return priorizarIpv4(secundario)
    }
}

object RetrofitClient {

    // URL permanente del API Gateway en producción
    const val BASE_URL = "https://sicrcb.dpdns.org/api/"
    private const val CLOUDFLARE_DOH_URL = "https://cloudflare-dns.com/dns-query"

    @Volatile
    private var cachedApiService: ApiService? = null

    private val tokenPersistScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }
    )

    // Cliente bootstrap sin DNS personalizado para evitar recursión al resolver DoH
    private val dohBootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val cloudflareDohDns: Dns by lazy {
        DnsOverHttps.Builder()
            .client(dohBootstrapClient)
            .url(CLOUDFLARE_DOH_URL.toHttpUrl())
            .bootstrapDnsHosts(
                InetAddress.getByName("1.1.1.1"),
                InetAddress.getByName("1.0.0.1")
            )
            .build()
    }

    private val customDns: Dns by lazy {
        FallbackIpv4Dns(
            primaryDohDnsProvider = { cloudflareDohDns },
            systemDns = Dns.SYSTEM
        )
    }

    private val baseHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(customDns)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val sharedPdfHttpClient: OkHttpClient by lazy {
        baseHttpClient.newBuilder()
            .readTimeout(90, TimeUnit.SECONDS)
            .build()
    }

    fun getServerRootUrl(): String = BASE_URL.removeSuffix("/api/")

    fun getPdfHttpClient(): OkHttpClient = sharedPdfHttpClient

    private class CookieAuthInterceptor(
        private val tokenManager: TokenManager
    ) : Interceptor {

        @Throws(IOException::class)
        override fun intercept(chain: Interceptor.Chain): Response {
            val solicitudOriginal = chain.request()
            val token = tokenManager.getCurrentToken()
            val requestBuilder = solicitudOriginal.newBuilder()
                .header("Accept", "application/json")

            if (!token.isNullOrBlank()) {
                requestBuilder
                    .header("Cookie", "sicrcb_token=$token")
                    .header("Authorization", "Bearer $token")
            }

            val response = chain.proceed(requestBuilder.build())

            val path = solicitudOriginal.url.encodedPath
            val esRutaPublicaAuth = path.contains("auth/login", ignoreCase = true) ||
                path.contains("auth/solicitar-recuperacion", ignoreCase = true) ||
                path.contains("auth/restablecer-password", ignoreCase = true) ||
                path.contains("auth/logout", ignoreCase = true)

            if (response.code == 401 && !esRutaPublicaAuth) {
                tokenManager.updateCachedTokenSync(null)
                tokenPersistScope.launch {
                    runCatching { tokenManager.clearToken() }
                }
                SessionEventBus.notifySessionExpired()
                return response
            }

            response.headers("Set-Cookie").forEach { cookie ->
                if (cookie.contains("sicrcb_token=")) {
                    val tokenValue = cookie
                        .substringAfter("sicrcb_token=")
                        .substringBefore(";")
                        .trim()
                    if (tokenValue.isNotEmpty()) {
                        tokenManager.updateCachedTokenSync(tokenValue)
                        tokenPersistScope.launch {
                            runCatching { tokenManager.saveToken(tokenValue) }
                        }
                    }
                }
            }

            return response
        }
    }

    fun init(tokenManager: TokenManager): ApiService {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BODY
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }
        val client = baseHttpClient.newBuilder()
            .addInterceptor(CookieAuthInterceptor(tokenManager))
            .addInterceptor(logging)
            .build()

        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
            .also { cachedApiService = it }
    }

    @Synchronized
    fun create(context: Context): ApiService {
        cachedApiService?.let { return it }
        return init(TokenManager.getInstance(context.applicationContext))
    }
}
