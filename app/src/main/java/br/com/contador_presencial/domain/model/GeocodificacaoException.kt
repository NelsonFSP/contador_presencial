package br.com.contador_presencial.domain.model

/**
 * Exceção de domínio lançada quando a consulta ao serviço de geocodificação falha.
 */
class GeocodificacaoException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
