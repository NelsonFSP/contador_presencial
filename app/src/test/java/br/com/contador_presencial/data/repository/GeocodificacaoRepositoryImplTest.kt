package br.com.contador_presencial.data.repository

import br.com.contador_presencial.data.remote.NominatimClientFactory
import br.com.contador_presencial.data.remote.api.NominatimApi
import br.com.contador_presencial.data.remote.dto.NominatimPlaceDto
import br.com.contador_presencial.domain.model.Coordenadas
import br.com.contador_presencial.domain.model.Endereco
import br.com.contador_presencial.domain.model.GeocodificacaoException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

class GeocodificacaoRepositoryImplTest {
    private lateinit var mockWebServer: MockWebServer

    @Before
    fun setUp() {
        mockWebServer = MockWebServer()
        mockWebServer.start()
    }

    @After
    fun tearDown() {
        mockWebServer.close()
    }

    @Test
    fun obterCoordenadasComposesQueryWithStreetNumberNeighborAndCityAndSendsUserAgent() =
        runTest {
            val expectedUserAgent = "contador_presencial/1.0 (https://github.com/NelsonFSP/contador_presencial)"
            mockWebServer.enqueue(
                MockResponse(
                    code = 200,
                    body =
                        """
                        [
                          {
                            "place_id": 1,
                            "display_name": "Rua Maracá, 123, Tijuca, Rio de Janeiro",
                            "lat": "-22.921234",
                            "lon": "-43.234567"
                          }
                        ]
                        """.trimIndent(),
                ),
            )

            val api =
                NominatimClientFactory.createApi(
                    baseUrl = mockWebServer.url("/").toString(),
                    okHttpClient = NominatimClientFactory.createOkHttpClient(userAgent = expectedUserAgent),
                )
            val repository =
                GeocodificacaoRepositoryImpl(
                    nominatimApi = api,
                    ioDispatcher = Dispatchers.Unconfined,
                )

            val endereco =
                sampleEndereco(
                    rua = "  Rua   Maracá ",
                    numero = 123,
                    bairro = " Tijuca ",
                    cidade = " Rio de   Janeiro ",
                )

            val result = repository.obterCoordenadas(endereco)

            val recordedRequest = mockWebServer.takeRequest()
            val requestUrl = recordedRequest.url
            assertEquals("/search", requestUrl.encodedPath)
            assertEquals("Rua Maracá, 123, Tijuca, Rio de Janeiro", requestUrl.queryParameter("q"))
            assertEquals("json", requestUrl.queryParameter("format"))
            assertEquals("5", requestUrl.queryParameter("limit"))
            assertEquals(expectedUserAgent, recordedRequest.headers["User-Agent"])
            assertEquals(Coordenadas(latitude = -22.921234, longitude = -43.234567), result)
        }

    @Test
    fun obterCoordenadasSkipsInvalidEntriesAndReturnsFirstValidCoordinates() =
        runTest {
            mockWebServer.enqueue(
                MockResponse(
                    code = 200,
                    body =
                        """
                        [
                          {
                            "display_name": "Invalid entry",
                            "lat": "95.0",
                            "lon": "-43.0"
                          },
                          {
                            "display_name": "Valid entry",
                            "lat": "-22.906847",
                            "lon": "-43.172896"
                          }
                        ]
                        """.trimIndent(),
                ),
            )

            val repository = createRepositoryWithMockServer()
            val result = repository.obterCoordenadas(sampleEndereco())

            assertEquals(Coordenadas(latitude = -22.906847, longitude = -43.172896), result)
        }

    @Test
    fun obterCoordenadasReturnsNullForEmptyResponseList() =
        runTest {
            mockWebServer.enqueue(MockResponse(code = 200, body = "[]"))

            val repository = createRepositoryWithMockServer()
            val result = repository.obterCoordenadas(sampleEndereco())

            assertNull(result)
        }

    @Test
    fun obterCoordenadasReturnsNullForMalformedOrOutOfRangeCoordinates() =
        runTest {
            mockWebServer.enqueue(
                MockResponse(
                    code = 200,
                    body =
                        """
                        [
                          { "display_name": "Non numeric", "lat": "abc", "lon": "-43.2" },
                          { "display_name": "NaN", "lat": "NaN", "lon": "-43.2" },
                          { "display_name": "Infinity", "lat": "Infinity", "lon": "-43.2" },
                          { "display_name": "Negative Infinity", "lat": "-22.9", "lon": "-Infinity" },
                          { "display_name": "Lat below min", "lat": "-90.0001", "lon": "-43.2" },
                          { "display_name": "Lat above max", "lat": "90.0001", "lon": "-43.2" },
                          { "display_name": "Lon below min", "lat": "-22.9", "lon": "-180.0001" },
                          { "display_name": "Lon above max", "lat": "-22.9", "lon": "180.0001" },
                          { "display_name": "Empty", "lat": "", "lon": "" }
                        ]
                        """.trimIndent(),
                ),
            )

            val repository = createRepositoryWithMockServer()
            val result = repository.obterCoordenadas(sampleEndereco())

            assertNull(result)
        }

    @Test
    fun obterCoordenadasThrowsGeocodificacaoExceptionOnHttpOrNetworkFailure() =
        runTest {
            mockWebServer.enqueue(MockResponse(code = 500, body = "Internal Server Error"))

            val repository = createRepositoryWithMockServer()
            var thrown: Throwable? = null
            try {
                repository.obterCoordenadas(sampleEndereco())
            } catch (t: Throwable) {
                thrown = t
            }

            assertNotNull(thrown)
            assertTrue(thrown is GeocodificacaoException)
        }

    @Test
    fun obterCoordenadasPropagatesCancellationExceptionWithoutMasking() =
        runTest {
            val started = CompletableDeferred<Unit>()
            val gate = CompletableDeferred<Unit>()
            val cancellableApi =
                object : NominatimApi {
                    override suspend fun search(
                        query: String,
                        format: String,
                        limit: Int,
                    ): List<NominatimPlaceDto> {
                        started.complete(Unit)
                        gate.await()
                        return emptyList()
                    }
                }
            val repository =
                GeocodificacaoRepositoryImpl(
                    nominatimApi = cancellableApi,
                    ioDispatcher = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler),
                )

            var caughtCancellation: CancellationException? = null
            var caughtOther: Throwable? = null

            val job =
                launch {
                    try {
                        repository.obterCoordenadas(sampleEndereco())
                    } catch (ce: CancellationException) {
                        caughtCancellation = ce
                        throw ce
                    } catch (t: Throwable) {
                        caughtOther = t
                    }
                }

            started.await()
            job.cancel()
            job.join()

            assertNotNull(caughtCancellation)
            assertNull(caughtOther)
        }

    private fun createRepositoryWithMockServer(): GeocodificacaoRepositoryImpl =
        GeocodificacaoRepositoryImpl(
            nominatimApi =
                NominatimClientFactory.createApi(
                    baseUrl = mockWebServer.url("/").toString(),
                    okHttpClient =
                        NominatimClientFactory.createOkHttpClient(
                            userAgent = "contador_presencial/1.0 (https://github.com/NelsonFSP/contador_presencial)",
                        ),
                ),
            ioDispatcher = Dispatchers.Unconfined,
        )

    private fun sampleEndereco(
        rua: String = "Rua Maracá",
        numero: Int = 123,
        bairro: String = "Tijuca",
        cidade: String = "Rio de Janeiro",
    ): Endereco =
        Endereco(
            id = UUID.randomUUID(),
            autorId = UUID.randomUUID(),
            rua = rua,
            numero = numero,
            complemento = "Sala 10",
            bairro = bairro,
            cidade = cidade,
            uf = "RJ",
        )
}
