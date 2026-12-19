package br.com.contador_presencial.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * DTO que representa um resultado retornado pelo endpoint `/search` da API Nominatim.
 */
@Serializable
data class NominatimPlaceDto(
    @SerialName("display_name")
    val displayName: String = "",
    @SerialName("lat")
    val lat: String = "",
    @SerialName("lon")
    val lon: String = "",
)
