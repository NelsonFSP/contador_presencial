package br.com.contador_presencial.domain.model

import java.util.UUID
import kotlin.time.Duration

/**
 * Representa um registro de permanência no endereço para relatórios futuros.
 */
data class HistoricoVisitas(
    val id: UUID,
    val enderecoId: UUID? = null,
    val dataVisita: String,
    val horas: Duration = Duration.ZERO,
    val registradoEmMillis: Long = 0L,
)
