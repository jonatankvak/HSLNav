package com.proj.hslnav.core.database

import android.content.ContextWrapper
import androidx.room.Room
import androidx.room.execSQL
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.proj.hslnav.core.database.internal.HslNavRoomDatabase
import org.junit.rules.ExternalResource

/** The real Room database in memory, on the SQLite that comes with `BundledSQLiteDriver`. */
internal class InMemoryDatabaseRule : ExternalResource() {
    // Room needs a context, but an in-memory database with its own driver takes nothing from it.
    val room: HslNavRoomDatabase = Room.inMemoryDatabaseBuilder(ContextWrapper(null), HslNavRoomDatabase::class.java)
        .setDriver(BundledSQLiteDriver())
        .build()

    override fun after() = room.close()

    /** For what a store cannot do itself, such as saving what another app version would have saved. */
    suspend fun execute(sql: String) = room.useWriterConnection { it.execSQL(sql) }

    /** Makes every later insert into [table] fail. */
    suspend fun failInsertsInto(table: String) =
        execute("CREATE TRIGGER fail_$table BEFORE INSERT ON $table BEGIN SELECT RAISE(ABORT, 'full'); END")

    /** The rows as they are saved: the text of each column by its name, without `rowId`. */
    suspend fun rows(table: String): List<Map<String, String?>> = room.useReaderConnection { connection ->
        connection.usePrepared("SELECT * FROM $table") { statement ->
            buildList {
                while (statement.step()) {
                    val columns = statement.getColumnNames().withIndex().filter { it.value != "rowId" }
                    add(
                        columns.associate { (i, name) ->
                            name to if (statement.isNull(i)) null else statement.getText(i)
                        },
                    )
                }
            }
        }
    }
}
