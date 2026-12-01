package dev.jketterer.leaflog.data.local.database

import dev.jketterer.leaflog.domain.models.SessionStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class BrewingVesselDaoTest {

    private val database = inMemoryDatabase()
    private val dao = database.brewingVesselDao()

    @BeforeTest
    fun seed() = runTest {
        database.seedForeignKeys()
    }

    @AfterTest
    fun close() = database.close()

    @Test
    fun `active vessels lead with the one last brewed in or added`() = runTest {
        database.teaSessionDao().upsertAll(
            listOf(
                row("older", null, 1, SessionStatus.COMPLETED, "mug", at(1)),
                row("newer", null, 1, SessionStatus.COMPLETED, "gaiwan", at(2)),
                // A later steep doesn't count, nor a deleted session
                row("steep", "older", 2, SessionStatus.COMPLETED, "vessel", at(9)),
                row("deleted", null, 1, SessionStatus.COMPLETED, "vessel", at(9)),
            ),
        )
        database.teaSessionDao().softDelete("deleted", timestamp = at(9).toEpochMilliseconds())
        dao.upsert(dao.getById("vessel")!!.copy(id = "added", name = "added", createdAt = at(3)))

        assertEquals(listOf("added", "gaiwan", "mug", "vessel"), dao.getActiveFlow().first().map { it.id })
    }
}
