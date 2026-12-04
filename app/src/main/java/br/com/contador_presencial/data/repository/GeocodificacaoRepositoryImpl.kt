package br.com.contador_presencial.data.repository

import br.com.contador_presencial.data.remote.api.NominatimApi
import br.com.contador_presencial.domain.model.Coordenadas
import br.com.contador_presencial.domain.model.Endereco
import br.com.contador_presencial.domain.model.GeocodificacaoException
import br.com.contador_presencial.domain.repository.GeocodificacaoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Implementação de [GeocodificacaoRepository] usando a API pública Nominatim (OpenStreetMap).
 */
class GeocodificacaoRepositoryImpl(
    private val nominatimApi: NominatimApi,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : GeocodificacaoRepository {
    override suspend fun obterCoordenadas(endereco: Endereco): Coordenadas? =
        withContext(ioDispatcher) {
            val query = buildQuery(endereco) ?: return@withContext null
            try {
                val results = nominatimApi.search(query = query)
                results.firstNotNullOfOrNull { place ->
                    parseValidCoordinates(
                        latText = place.lat,
                        lonText = place.lon,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                throw GeocodificacaoException("Falha ao obter coordenadas para o endereço", e)
            }
        }

    internal fun buildQuery(endereco: Endereco): String? {
        val parts =
            listOf(
                normalizeTextPart(endereco.rua),
                endereco.numero.takeIf { it > 0 }?.toString().orEmpty(),
                normalizeTextPart(endereco.bairro),
                normalizeTextPart(endereco.cidade),
            ).filter { it.isNotEmpty() }

        return parts.takeIf { it.isNotEmpty() }?.joinToString(separator = ", ")
    }

    private fun normalizeTextPart(value: String): String =
        value.trim().replace(WHITESPACE_REGEX, " ")

    private fun parseValidCoordinates(
        latText: String,
        lonText: String,
    ): Coordenadas? {
        val trimmedLat = latText.trim()
        val trimmedLon = lonText.trim()
        if (trimmedLat.isEmpty() || trimmedLon.isEmpty()) return null

        val latitude = trimmedLat.toDoubleOrNull() ?: return null
        val longitude = trimmedLon.toDoubleOrNull() ?: return null

        if (!latitude.isFinite() || !longitude.isFinite()) return null
        if (latitude !in MIN_LATITUDE..MAX_LATITUDE) return null
        if (longitude !in MIN_LONGITUDE..MAX_LONGITUDE) return null

        return Coordenadas(
            latitude = latitude,
            longitude = longitude,
        )
    }

    private companion object {
        const val MIN_LATITUDE = -90.0
        const val MAX_LATITUDE = 90.0
        const val MIN_LONGITUDE = -180.0
        const val MAX_LONGITUDE = 180.0
        val WHITESPACE_REGEX = Regex("\\s+")
    }
}
