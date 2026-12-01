package dev.jketterer.leaflog.data.repositories

import dev.jketterer.leaflog.data.local.database.dao.BrewingVesselDao
import dev.jketterer.leaflog.data.mappers.toBrewingVessel
import dev.jketterer.leaflog.data.mappers.toEntity
import dev.jketterer.leaflog.domain.models.BrewingVessel
import dev.jketterer.leaflog.domain.repositories.BrewingVesselRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.Instant

class BrewingVesselRepositoryImpl(
    private val brewingVesselDao: BrewingVesselDao,
    private val clock: Clock,
) : BrewingVesselRepository {
    override fun getAllFlow(): Flow<List<BrewingVessel>> {
        return brewingVesselDao.getAllFlow().map { entities ->
            entities.map { it.toBrewingVessel() }
        }
    }

    override suspend fun getAll(): List<BrewingVessel> {
        return brewingVesselDao.getAll().map { it.toBrewingVessel() }
    }

    override suspend fun getById(id: String): BrewingVessel? {
        return brewingVesselDao.getById(id)?.toBrewingVessel()
    }

    override fun getByIdFlow(id: String): Flow<BrewingVessel?> {
        return brewingVesselDao.getByIdFlow(id).map { it?.toBrewingVessel() }
    }

    override suspend fun upsert(vessel: BrewingVessel) {
        brewingVesselDao.upsert(vessel.toEntity())
    }

    override suspend fun delete(id: String) {
        val timestamp = clock.now().toEpochMilliseconds()
        brewingVesselDao.softDelete(id, timestamp)
    }

    override suspend fun initializeDefaults() {
        val count = brewingVesselDao.count()
        if (count > 0) return

        val defaults = getDefaultVessels()
        brewingVesselDao.upsertAll(defaults.map { it.toEntity() })
    }

    override fun getActiveFlow(): Flow<List<BrewingVessel>> {
        return brewingVesselDao.getActiveFlow().map { entities ->
            entities.map { it.toBrewingVessel() }
        }
    }

    override suspend fun getActive(): List<BrewingVessel> {
        return getActiveFlow().first()
    }

    override suspend fun countActive(): Int {
        return brewingVesselDao.countActive()
    }

    private fun getDefaultVessels(): List<BrewingVessel> {
        // Epoch 0, so any edit restored from a backup beats an untouched seed
        val now = Instant.fromEpochMilliseconds(0)
        return listOf(
            BrewingVessel(
                id = "gaiwan",
                name = "Gaiwan",
                iconName = "gaiwan",
                capacityMl = 120,
                isSystemDefault = true,
                displayOrder = 0,
                createdAt = now,
                updatedAt = now
            ),
            BrewingVessel(
                id = "teapot",
                name = "Teapot",
                iconName = "teapot",
                capacityMl = 400,
                isSystemDefault = true,
                displayOrder = 1,
                createdAt = now,
                updatedAt = now
            ),
            BrewingVessel(
                id = "kyusu",
                name = "Kyusu",
                iconName = "kyusu",
                capacityMl = 250,
                isSystemDefault = true,
                displayOrder = 2,
                createdAt = now,
                updatedAt = now
            ),
            BrewingVessel(
                id = "mug",
                name = "Mug",
                iconName = "mug",
                capacityMl = 350,
                isSystemDefault = true,
                displayOrder = 3,
                createdAt = now,
                updatedAt = now
            )
        )
    }
}