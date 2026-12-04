package br.com.contador_presencial.domain.repository

import br.com.contador_presencial.domain.model.Coordenadas
import br.com.contador_presencial.domain.model.Endereco

/**
 * Contrato de geocodificação para obtenção de coordenadas a partir de um endereço.
 */
interface GeocodificacaoRepository {
    suspend fun obterCoordenadas(endereco: Endereco): Coordenadas?
}
