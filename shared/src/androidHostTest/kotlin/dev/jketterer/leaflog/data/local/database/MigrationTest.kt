package dev.jketterer.leaflog.data.local.database

import androidx.room.util.TableInfo
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MigrationTest {

    @Test
    fun `5 to 6 produces the exported version 6 schema and keeps sessions`() {
        val connection = createFromSchema(5)
        connection.execSQL(
            """
            INSERT INTO tea_session (id, teaId, steepNumber, status, vesselId, waterType,
                timestamp, brewingTime, temperatureCelsius, waterQuantityMl, photos, syncStatus,
                createdAt, updatedAt)
            VALUES ('s1', 't1', 1, 'COMPLETED', 'v1', 'FILTERED', 0, 30000, 95.0, 100.0, '[]',
                'LOCAL', 0, 0)
            """
        )

        MIGRATION_5_6.migrate(connection)

        assertSchemaMatches(connection, 6)
        connection.prepare("SELECT id, timerTotalMs FROM tea_session").use {
            assertTrue(it.step())
            assertEquals("s1", it.getText(0))
            assertTrue(it.isNull(1))
        }
        connection.close()
    }

    @Test
    fun `6 to 7 produces the exported version 7 schema and moves session fields to the parent`() {
        val connection = createFromSchema(6)
        connection.execSQL(
            "INSERT INTO tea (id, name, teaTypeId, photos, isFavorite, totalSessions, " +
                "createdAt, updatedAt, syncStatus) " +
                "VALUES ('t1', 'Tea', 'type', '[]', 0, 0, 0, 0, 'LOCAL')",
        )
        // Left mid-steep on steep 1
        connection.insertV6Steep("one", null, 1, "IN_PROGRESS")
        // Version 6 completed the parent when steep 2 started
        connection.insertV6Steep("gongfu", null, 1, "COMPLETED")
        connection.insertV6Steep("gongfu-2", "gongfu", 2, "COMPLETED")
        connection.insertV6Steep("gongfu-3", "gongfu", 3, "IN_PROGRESS")
        connection.insertV6Steep("done", null, 1, "COMPLETED")
        connection.insertV6Steep("done-2", "done", 2, "COMPLETED")
        // A deleted steep doesn't keep its session open
        connection.insertV6Steep("gone", null, 1, "COMPLETED")
        connection.insertV6Steep("gone-2", "gone", 2, "IN_PROGRESS", deletedAt = 1)

        MIGRATION_6_7.migrate(connection)

        assertSchemaMatches(connection, 7)
        val rows = connection.prepare(
            "SELECT id, status, vesselId, waterType, teaQuantityGrams, location, " +
                "usedConfigurationId, actualBrewingTimeMs FROM tea_session ORDER BY id",
        ).use { statement ->
            buildMap {
                while (statement.step()) {
                    put(
                        statement.getText(0),
                        List(7) { statement.textOrNull(it + 1) },
                    )
                }
            }
        }
        val sessionFields = listOf("v1", "FILTERED", "5.0", "desk", "c1")

        assertEquals(
            mapOf(
                "done" to listOf("COMPLETED") + sessionFields + null,
                "done-2" to listOf("COMPLETED", null, null, null, null, null, null),
                "gone" to listOf("COMPLETED") + sessionFields + null,
                "gone-2" to listOf("IN_PROGRESS", null, null, null, null, null, null),
                "gongfu" to listOf("IN_PROGRESS") + sessionFields + null,
                "gongfu-2" to listOf("COMPLETED", null, null, null, null, null, null),
                "gongfu-3" to listOf("IN_PROGRESS", null, null, null, null, null, null),
                "one" to listOf("IN_PROGRESS") + sessionFields + null,
            ),
            rows,
        )
        connection.prepare("SELECT totalSessions FROM tea").use {
            assertTrue(it.step())
            assertEquals(2, it.getLong(0))
        }
        connection.close()
    }
    @Test
    fun `7 to 8 produces the exported version 8 schema and restores what live rows use`() {
        val connection = createFromSchema(7)
        listOf(
            "INSERT INTO tea_type (id, name, colorHex, isSystemDefault, displayOrder, " +
                "createdAt, updatedAt, deletedAt) VALUES " +
                "('type', 'Oolong', '#000000', 0, 0, 0, 0, NULL), " +
                "('used-type', 'Green', '#000000', 0, 0, 0, 0, 1), " +
                "('unused-type', 'White', '#000000', 0, 0, 0, 0, 2)",
            "INSERT INTO tea (id, name, teaTypeId, purchasePrice, stockAmount, photos, " +
                "isFavorite, totalSessions, createdAt, updatedAt, deletedAt, syncStatus) VALUES " +
                "('brewed', 'Brewed', 'used-type', 12.5, 3, '[]', 0, 0, 0, 0, 5, 'LOCAL_ONLY'), " +
                "('typo', 'Typo', 'type', NULL, NULL, '[]', 0, 0, 0, 0, 6, 'LOCAL_ONLY'), " +
                "('live', 'Live', 'type', NULL, NULL, '[]', 0, 0, 0, 0, NULL, 'LOCAL_ONLY')",
            "INSERT INTO brewing_vessel (id, name, isSystemDefault, isArchived, displayOrder, " +
                "createdAt, updatedAt, deletedAt, syncStatus) VALUES " +
                "('used-vessel', 'Gaiwan', 0, 0, 0, 0, 0, 7, 'LOCAL_ONLY'), " +
                "('unused-vessel', 'Mug', 0, 0, 0, 0, 0, 8, 'LOCAL_ONLY'), " +
                "('vessel', 'Pot', 0, 0, 0, 0, 0, NULL, 'LOCAL_ONLY')",
            "INSERT INTO tea_session (id, teaId, parentSessionId, steepNumber, status, " +
                "vesselId, timestamp, brewingTime, temperatureCelsius, waterQuantityMl, photos, " +
                "syncStatus, createdAt, updatedAt, deletedAt) VALUES " +
                "('s1', 'brewed', NULL, 1, 'COMPLETED', 'used-vessel', 0, 30000, 95.0, 100.0, " +
                "'[]', 'LOCAL_ONLY', 0, 0, NULL), " +
                "('s2', 'typo', NULL, 1, 'COMPLETED', 'unused-vessel', 0, 30000, 95.0, 100.0, " +
                "'[]', 'LOCAL_ONLY', 0, 0, 1)",
        ).forEach { connection.execSQL(it) }
        connection.insertV7Method("inactive", "live", "vessel", isActive = false, updatedAt = 9)
        connection.insertV7Method("typo-method", "typo", "vessel")
        connection.insertV7Method("mug-method", "live", "unused-vessel")
        connection.insertV7Method("kept", "brewed", "used-vessel")

        MIGRATION_7_8.migrate(connection)

        assertSchemaMatches(connection, 8)
        assertEquals(
            mapOf(
                "brewed" to listOf("5", null),
                "live" to listOf(null, null),
                "typo" to listOf(null, "6"),
            ),
            connection.rows("SELECT id, finishedAt, deletedAt FROM tea"),
        )
        assertEquals(
            mapOf(
                "unused-vessel" to listOf("0", "8"),
                "used-vessel" to listOf("1", null),
                "vessel" to listOf("0", null),
            ),
            connection.rows("SELECT id, isArchived, deletedAt FROM brewing_vessel"),
        )
        assertEquals(
            mapOf(
                "type" to listOf(null),
                "unused-type" to listOf("2"),
                "used-type" to listOf(null),
            ),
            connection.rows("SELECT id, deletedAt FROM tea_type"),
        )
        assertEquals(
            mapOf(
                "inactive" to listOf("9"),
                "kept" to listOf(null),
                "mug-method" to listOf("8"),
                "typo-method" to listOf("6"),
            ),
            connection.rows("SELECT id, deleted_at FROM brewing_configurations"),
        )
        connection.close()
    }

    @Test
    fun `8 to 9 produces the exported version 9 schema and leaves methods without a plan`() {
        val connection = createFromSchema(8)
        connection.execSQL(
            "INSERT INTO brewing_configurations (id, tea_id, vessel_id, water_quantity_ml, " +
                "temperature_celsius, brewing_time, water_type, times_used, is_pinned, " +
                "pinned_sort_order, created_at, updated_at) " +
                "VALUES ('m1', 't1', 'v1', 100.0, 95.0, 30000, 'FILTERED', 0, 0, 0, 0, 0)",
        )

        MIGRATION_8_9.migrate(connection)

        assertSchemaMatches(connection, 9)
        assertEquals(
            mapOf("m1" to listOf<String?>(null, "{}")),
            connection.rows("SELECT id, steep_increment, steep_overrides FROM brewing_configurations"),
        )
        connection.close()
    }

    @Test
    fun `9 to 10 produces the exported version 10 schema and leaves methods and sessions unrinsed`() {
        val connection = createFromSchema(9)
        connection.execSQL(
            "INSERT INTO brewing_configurations (id, tea_id, vessel_id, water_quantity_ml, " +
                "temperature_celsius, brewing_time, water_type, times_used, is_pinned, " +
                "pinned_sort_order, created_at, updated_at) " +
                "VALUES ('m1', 't1', 'v1', 100.0, 95.0, 30000, 'FILTERED', 0, 0, 0, 0, 0)",
        )

        MIGRATION_9_10.migrate(connection)

        assertSchemaMatches(connection, 10)
        assertEquals(
            mapOf("m1" to listOf<String?>("0")),
            connection.rows("SELECT id, rinse FROM brewing_configurations"),
        )
        connection.close()
    }

    @Test
    fun `10 to 11 produces the exported version 11 schema`() {
        val connection = createFromSchema(10)

        MIGRATION_10_11.migrate(connection)

        assertSchemaMatches(connection, 11)
        connection.close()
    }

    @Test
    fun `11 to 12 produces the exported version 12 schema and moves steep 1's note to the session`() {
        val connection = createFromSchema(11)
        connection.execSQL(
            "INSERT INTO tea_session (id, teaId, parentSessionId, steepNumber, status, timestamp, " +
                "brewingTime, temperatureCelsius, waterQuantityMl, notes, photos, syncStatus, " +
                "createdAt, updatedAt) VALUES " +
                "('s1', 't1', NULL, 1, 'COMPLETED', 0, 30000, 95.0, 100.0, 'Lovely', '[]', " +
                "'LOCAL_ONLY', 0, 0), " +
                "('s1-2', 't1', 's1', 2, 'COMPLETED', 0, 30000, 95.0, 100.0, 'Bitter', '[]', " +
                "'LOCAL_ONLY', 0, 0), " +
                "('quiet', 't1', NULL, 1, 'COMPLETED', 0, 30000, 95.0, 100.0, NULL, '[]', " +
                "'LOCAL_ONLY', 0, 0)",
        )

        MIGRATION_11_12.migrate(connection)

        assertSchemaMatches(connection, 12)
        assertEquals(
            mapOf(
                "quiet" to listOf(null, null),
                "s1" to listOf("Lovely", null),
                "s1-2" to listOf(null, "Bitter"),
            ),
            connection.rows("SELECT id, sessionNotes, notes FROM tea_session"),
        )
        connection.close()
    }

    @Test
    fun `12 to 13 produces the exported version 13 schema and replays a method's session`() {
        val connection = createFromSchema(12)
        connection.execSQL(
            "INSERT INTO brewing_configurations (id, tea_id, vessel_id, water_quantity_ml, " +
                "temperature_celsius, brewing_time, water_type, source_session_id, times_used, " +
                "is_pinned, pinned_sort_order, created_at, updated_at) VALUES " +
                "('saved', 't1', 'v1', 100.0, 95.0, 30000, 'FILTERED', 'source', 0, 0, 0, 0, 0), " +
                "('orphaned', 't1', 'v1', 100.0, 95.0, 30000, 'FILTERED', 'deleted', 0, 0, 0, 0, 0)",
        )
        // Saving a method counted its session as the method's first use
        connection.insertV12Session("source", method = "saved")
        connection.insertV12Session("deleted", deletedAt = 1)
        connection.insertV12Session("on-method", method = "saved")
        connection.insertV12Session("on-orphaned", method = "orphaned")
        connection.insertV12Session("brewed-again", method = "saved", plan = "deleted")

        MIGRATION_12_13.migrate(connection)

        assertSchemaMatches(connection, 13)
        assertEquals(
            mapOf(
                "brewed-again" to listOf("deleted"),
                "deleted" to listOf(null),
                "on-method" to listOf("source"),
                "on-orphaned" to listOf(null),
                "source" to listOf(null),
            ),
            connection.rows("SELECT id, planSessionId FROM tea_session"),
        )
        connection.close()
    }

    @Test
    fun `13 to 14 produces the exported version 14 schema and dates every tag to the epoch`() {
        val connection = createFromSchema(13)
        connection.execSQL(
            "INSERT INTO tasting_tag (id, key, name, isCustom, displayOrder) VALUES " +
                "('floral', 'floral', NULL, 0, 0), ('t1', NULL, 'Orchid', 1, 23)",
        )

        MIGRATION_13_14.migrate(connection)

        assertSchemaMatches(connection, 14)
        assertEquals(
            mapOf("floral" to listOf("0"), "t1" to listOf("0")),
            connection.rows("SELECT id, updatedAt FROM tasting_tag"),
        )
        connection.close()
    }

    @Test
    fun `14 to 15 produces the exported version 15 schema and leaves every tea never edited`() {
        val connection = createFromSchema(14)
        connection.execSQL(
            "INSERT INTO tea_type (id, name, colorHex, isSystemDefault, displayOrder, createdAt, updatedAt) " +
                "VALUES ('green', 'Green', '#4CAF50', 1, 0, 0, 0)",
        )
        connection.execSQL(
            "INSERT INTO tea (id, name, teaTypeId, photos, isFavorite, totalSessions, createdAt, updatedAt, " +
                "syncStatus) VALUES ('tea', 'Dragon Well', 'green', '[]', 0, 0, 0, 0, 'LOCAL_ONLY')",
        )

        MIGRATION_14_15.migrate(connection)

        assertSchemaMatches(connection, 15)
        assertEquals(mapOf("tea" to listOf(null)), connection.rows("SELECT id, editedAt FROM tea"))
        connection.close()
    }
}

private fun SQLiteStatement.textOrNull(index: Int) = if (isNull(index)) null else getText(index)

/** Every row of [sql], keyed by its first column, the rest as text. */
private fun SQLiteConnection.rows(sql: String) = prepare(sql).use { statement ->
    buildMap {
        while (statement.step()) {
            put(
                statement.getText(0),
                List(statement.getColumnCount() - 1) { statement.textOrNull(it + 1) },
            )
        }
    }
}

private fun SQLiteConnection.insertV7Method(
    id: String,
    teaId: String,
    vesselId: String,
    isActive: Boolean = true,
    updatedAt: Long = 0,
) = execSQL(
    """
    INSERT INTO brewing_configurations (id, tea_id, vessel_id, water_quantity_ml,
        temperature_celsius, brewing_time, water_type, times_used, is_active, is_pinned,
        pinned_sort_order, created_at, updated_at)
    VALUES ('$id', '$teaId', '$vesselId', 100.0, 95.0, 30000, 'FILTERED', 0,
        ${if (isActive) 1 else 0}, 0, 0, 0, $updatedAt)
    """,
)

private fun SQLiteConnection.insertV12Session(
    id: String,
    method: String? = null,
    plan: String? = null,
    deletedAt: Long? = null,
) = execSQL(
    """
    INSERT INTO tea_session (id, teaId, parentSessionId, steepNumber, status, vesselId,
        waterType, usedConfigurationId, planSessionId, timestamp, brewingTime,
        temperatureCelsius, waterQuantityMl, photos, syncStatus, createdAt, updatedAt, deletedAt)
    VALUES ('$id', 't1', NULL, 1, 'COMPLETED', 'v1', 'FILTERED', ${method?.let { "'$it'" }},
        ${plan?.let { "'$it'" }}, 0, 30000, 95.0, 100.0, '[]', 'LOCAL_ONLY', 0, 0, $deletedAt)
    """,
)

private fun SQLiteConnection.insertV6Steep(
    id: String,
    parentId: String?,
    steepNumber: Int,
    status: String,
    deletedAt: Long? = null,
) = execSQL(
    """
    INSERT INTO tea_session (id, teaId, parentSessionId, steepNumber, status, teaQuantityGrams,
        vesselId, waterType, location, usedConfigurationId, averageRating, timestamp,
        brewingTime, temperatureCelsius, waterQuantityMl, photos, syncStatus, createdAt,
        updatedAt, deletedAt)
    VALUES ('$id', 't1', ${parentId?.let { "'$it'" }}, $steepNumber, '$status', 5.0, 'v1',
        'FILTERED', 'desk', 'c1', 4.0, $steepNumber, 30000, 95.0, 100.0, '[]', 'LOCAL', 0, 0,
        $deletedAt)
    """,
)

private val schemaDir = File("schemas/${LeafLogDatabase::class.qualifiedName}")

private fun schema(version: Int): JsonObject =
    Json.parseToJsonElement(File(schemaDir, "$version.json").readText())
        .jsonObject.getValue("database").jsonObject

private val JsonObject.entities
    get() = getValue("entities").jsonArray.map { it.jsonObject }

private fun JsonObject.string(key: String) = getValue(key).jsonPrimitive.content

/** An in-memory database built from an exported schema, as Room would have created it. */
private fun createFromSchema(version: Int): SQLiteConnection {
    val connection = BundledSQLiteDriver().open(":memory:")
    schema(version).entities.forEach { entity ->
        val table = entity.string("tableName")
        val statements = listOf(entity.string("createSql")) +
            entity["indices"]?.jsonArray.orEmpty().map { it.jsonObject.string("createSql") }
        statements.forEach { connection.execSQL(it.replace("\${TABLE_NAME}", table)) }
    }
    return connection
}

/** Compares every table the way Room validates on open: columns, foreign keys and indices. */
private fun assertSchemaMatches(migrated: SQLiteConnection, version: Int) {
    createFromSchema(version).use { expected ->
        schema(version).entities.map { it.string("tableName") }.forEach { table ->
            assertEquals(
                TableInfo.read(expected, table).asEntity(),
                TableInfo.read(migrated, table),
                "Table $table differs from $version.json",
            )
        }
    }
}

/**
 * Room checks a column's default only when the entity declares one, so `ADD COLUMN ... DEFAULT
 * NULL` passes on device. Marking the expected side as entity-sourced applies the same leniency.
 */
private fun TableInfo.asEntity() = TableInfo(
    name,
    columns.mapValues { (_, c) ->
        TableInfo.Column(
            c.name, c.type, c.notNull, c.primaryKeyPosition, c.defaultValue,
            TableInfo.CREATED_FROM_ENTITY,
        )
    },
    foreignKeys,
    indices,
)
