package br.com.contador_presencial.data.remote.api

import br.com.contador_presencial.data.remote.dto.NominatimPlaceDto
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Definição Retrofit dos endpoints da API pública Nominatim (OpenStreetMap).
 */
interface NominatimApi {
    @GET("search")
    suspend fun search(
        @Query("q") query: String,
        @Query("format") format: String = FORMAT_JSON,
        @Query("limit") limit: Int = DEFAULT_LIMIT,
    ): List<NominatimPlaceDto>

    companion object {
        const val BASE_URL = "https://nominatim.openstreetmap.org/"
        const val FORMAT_JSON = "json"
        const val DEFAULT_LIMIT = 5
    }
}
