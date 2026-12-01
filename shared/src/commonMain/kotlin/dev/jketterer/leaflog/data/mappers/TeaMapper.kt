package dev.jketterer.leaflog.data.mappers

import dev.jketterer.leaflog.data.local.database.entities.TeaEntity
import dev.jketterer.leaflog.domain.models.Tea

fun TeaEntity.toTea(): Tea {
    return Tea(
        id = id,
        name = name,
        teaTypeId = teaTypeId,
        origin = origin,
        producer = producer,
        purchaseDate = purchaseDate,
        defaultTemperatureCelsius = defaultTemperatureCelsius,
        description = description,
        photos = photos,
        isFavorite = isFavorite,
        totalSessions = totalSessions,
        averageRating = averageRating,
        lastBrewedAt = lastBrewedAt,
        finishedAt = finishedAt,
        editedAt = editedAt,
        userId = userId,
        syncStatus = syncStatus,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
    )
}

fun Tea.toEntity(): TeaEntity {
    return TeaEntity(
        id = id,
        name = name,
        teaTypeId = teaTypeId,
        origin = origin,
        producer = producer,
        purchaseDate = purchaseDate,
        defaultTemperatureCelsius = defaultTemperatureCelsius,
        description = description,
        photos = photos,
        isFavorite = isFavorite,
        totalSessions = totalSessions,
        averageRating = averageRating,
        lastBrewedAt = lastBrewedAt,
        finishedAt = finishedAt,
        editedAt = editedAt,
        userId = userId,
        syncStatus = syncStatus,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
    )
}