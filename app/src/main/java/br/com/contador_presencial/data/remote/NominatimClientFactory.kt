package br.com.contador_presencial.data.remote

import br.com.contador_presencial.BuildConfig
import br.com.contador_presencial.data.remote.api.NominatimApi
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Fábrica responsável por criar e configurar o cliente HTTP e a interface Retrofit do Nominatim.
 */
object NominatimClientFactory {
    private const val TIMEOUT_SECONDS = 15L
    private const val PROJECT_CONTACT_URL = "https://github.com/NelsonFSP/contador_presencial"

    fun defaultUserAgent(versionName: String = BuildConfig.VERSION_NAME): String =
        "contador_presencial/$versionName ($PROJECT_CONTACT_URL)"

    fun createJson(): Json =
        Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

    fun createOkHttpClient(userAgent: String = defaultUserAgent()): OkHttpClient {
        val headerInterceptor =
            Interceptor { chain ->
                val request =
                    chain.request()
                        .newBuilder()
                        .header("User-Agent", userAgent)
                        .header("Accept", "application/json")
                        .build()
                chain.proceed(request)
            }

        return OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .addInterceptor(headerInterceptor)
            .build()
    }

    fun createApi(
        baseUrl: String = NominatimApi.BASE_URL,
        okHttpClient: OkHttpClient = createOkHttpClient(),
        json: Json = createJson(),
    ): NominatimApi =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(NominatimApi::class.java)
}
