package br.com.contador_presencial.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import br.com.contador_presencial.data.local.converter.RoomTypeConverters
import br.com.contador_presencial.data.local.dao.AutorDao
import br.com.contador_presencial.data.local.dao.EnderecoDao
import br.com.contador_presencial.data.local.dao.HistoricoVisitasDao
import br.com.contador_presencial.data.local.entity.AutorEntity
import br.com.contador_presencial.data.local.entity.EnderecoEntity
import br.com.contador_presencial.data.local.entity.HistoricoVisitasEntity

/**
 * Banco de dados local Room do aplicativo Contador Presencial.
 *
 * Controle de versionamento e migrações:
 * - Sempre incremente [DATABASE_VERSION] ao alterar entidades, colunas ou índices.
 * - Mantenha `exportSchema = true` para gerar o histórico em `app/schemas`.
 * - Registre objetos `Migration(from, to)` explícitos ou `@AutoMigration` no builder em
 *   [buildInstance] para preservar dados existentes sem perda entre versões.
 */
@Database(
    entities = [
        AutorEntity::class,
        EnderecoEntity::class,
        HistoricoVisitasEntity::class,
    ],
    version = AppDatabase.DATABASE_VERSION,
    exportSchema = true,
)
@TypeConverters(RoomTypeConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun autorDao(): AutorDao

    abstract fun enderecoDao(): EnderecoDao

    abstract fun historicoVisitasDao(): HistoricoVisitasDao

    companion object {
        const val DATABASE_NAME = "contador_presencial.db"
        const val DATABASE_VERSION = 2

        val MIGRATION_1_2: Migration =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "ALTER TABLE endereco ADD COLUMN raio_metros REAL NOT NULL DEFAULT 100.0",
                    )
                    db.execSQL(
                        "ALTER TABLE historico_visitas ADD COLUMN data_visita TEXT NOT NULL DEFAULT ''",
                    )
                    db.execSQL(
                        "ALTER TABLE historico_visitas ADD COLUMN registrado_em_millis INTEGER NOT NULL DEFAULT 0",
                    )
                    db.execSQL(
                        "UPDATE historico_visitas SET data_visita = date('now', '-' || rowid || ' days') WHERE data_visita = ''",
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS index_historico_visitas_data_visita ON historico_visitas (data_visita)",
                    )
                }
            }

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: buildInstance(context.applicationContext).also { instance = it }
            }

        private fun buildInstance(appContext: Context): AppDatabase =
            Room.databaseBuilder(
                appContext,
                AppDatabase::class.java,
                DATABASE_NAME,
            ).addMigrations(MIGRATION_1_2)
                .build()
    }
}
