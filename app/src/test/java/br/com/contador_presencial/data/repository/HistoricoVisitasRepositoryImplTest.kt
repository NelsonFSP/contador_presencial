package br.com.contador_presencial.data.repository

import br.com.contador_presencial.data.local.dao.HistoricoVisitasDao
import br.com.contador_presencial.data.local.entity.HistoricoVisitasEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class HistoricoVisitasRepositoryImplTest {
    @Test
    fun registrarPresencaDiariaPermitsAtMostOneVisitPerDay() =
        runTest {
            val dao = FakeHistoricoVisitasDao()
            val repository =
                HistoricoVisitasRepositoryImpl(
                    historicoVisitasDao = dao,
                    ioDispatcher = Dispatchers.Unconfined,
                )
            val enderecoId = UUID.randomUUID()

            val firstAttempt =
                repository.registrarPresencaDiaria(
                    enderecoId = enderecoId,
                    dataVisita = "2026-12-11",
                    registradoEmMillis = 1_000L,
                )
            val secondAttemptSameDay =
                repository.registrarPresencaDiaria(
                    enderecoId = enderecoId,
                    dataVisita = "2026-12-11",
                    registradoEmMillis = 2_000L,
                )
            val nextDayAttempt =
                repository.registrarPresencaDiaria(
                    enderecoId = enderecoId,
                    dataVisita = "2026-12-12",
                    registradoEmMillis = 3_000L,
                )

            assertTrue(firstAttempt)
            assertFalse(secondAttemptSameDay)
            assertTrue(nextDayAttempt)

            val all = repository.observeAll().first()
            assertEquals(2, all.size)
            assertEquals(listOf("2026-12-11", "2026-12-12"), all.map { it.dataVisita })
        }

    @Test
    fun registrarPresencaDiariaDeduplicatesConcurrentCallsOnSameDay() =
        runTest {
            val dao = FakeHistoricoVisitasDao()
            val repository =
                HistoricoVisitasRepositoryImpl(
                    historicoVisitasDao = dao,
                    ioDispatcher = Dispatchers.Default,
                )
            val enderecoId = UUID.randomUUID()

            val results =
                (1..10).map { index ->
                    async {
                        repository.registrarPresencaDiaria(
                            enderecoId = enderecoId,
                            dataVisita = "2026-12-11",
                            registradoEmMillis = index * 100L,
                        )
                    }
                }.awaitAll()

            assertEquals(1, results.count { it })
            assertEquals(9, results.count { !it })
            assertEquals(1, repository.getAll().size)
        }
}

private class FakeHistoricoVisitasDao : HistoricoVisitasDao {
    private val items = linkedMapOf<UUID, HistoricoVisitasEntity>()
    private val flow = MutableStateFlow<List<HistoricoVisitasEntity>>(emptyList())

    override suspend fun insert(registro: HistoricoVisitasEntity): Long {
        require(!items.containsKey(registro.id)) { "ID duplicado: ${registro.id}" }
        require(items.values.none { it.dataVisita == registro.dataVisita }) {
            "Presença duplicada para o dia ${registro.dataVisita}"
        }
        items[registro.id] = registro
        emit()
        return 1L
    }

    override suspend fun insertAll(registros: List<HistoricoVisitasEntity>): List<Long> = registros.map { insert(it) }

    override suspend fun getById(id: UUID): HistoricoVisitasEntity? = items[id]

    override fun observeById(id: UUID): Flow<HistoricoVisitasEntity?> = flow.map { list -> list.firstOrNull { it.id == id } }

    override suspend fun getAll(): List<HistoricoVisitasEntity> = items.values.toList()

    override fun observeAll(): Flow<List<HistoricoVisitasEntity>> = flow

    override suspend fun getByEnderecoId(enderecoId: UUID): List<HistoricoVisitasEntity> =
        items.values.filter { it.enderecoId == enderecoId }

    override suspend fun getByDataVisita(dataVisita: String): HistoricoVisitasEntity? =
        items.values.firstOrNull { it.dataVisita == dataVisita }

    override suspend fun existsByDataVisita(dataVisita: String): Boolean =
        items.values.any { it.dataVisita == dataVisita }

    override suspend fun update(registro: HistoricoVisitasEntity): Int {
        if (!items.containsKey(registro.id)) return 0
        items[registro.id] = registro
        emit()
        return 1
    }

    override suspend fun updateAll(registros: List<HistoricoVisitasEntity>): Int = registros.sumOf { update(it) }

    override suspend fun delete(registro: HistoricoVisitasEntity): Int = deleteById(registro.id)

    override suspend fun deleteAll(registros: List<HistoricoVisitasEntity>): Int = registros.sumOf { delete(it) }

    override suspend fun deleteById(id: UUID): Int {
        val removed = items.remove(id) != null
        if (removed) emit()
        return if (removed) 1 else 0
    }

    private fun emit() {
        flow.value = items.values.toList()
    }
}
