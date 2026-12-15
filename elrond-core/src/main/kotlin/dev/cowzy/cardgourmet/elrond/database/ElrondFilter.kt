package dev.cowzy.cardgourmet.elrond.database

import dev.cowzy.cardgourmet.chef.commons.model.GameType
import dev.cowzy.cardgourmet.commons.OffsetDateTimeSerializer
import dev.cowzy.cardgourmet.commons.UUIDSerializer
import dev.cowzy.kuery.annnotation.BangerTable
import kotlinx.serialization.Serializable
import java.time.OffsetDateTime
import java.util.UUID

@Serializable
@BangerTable("elrond_filters")
data class ElrondFilter(
    @Serializable(with = UUIDSerializer::class)
    val id: UUID,
    @Serializable(with = UUIDSerializer::class)
    val categoryId: UUID?,
    val game: GameType,
    val primaryKeyword: String,
    val secondaryKeywords: List<String>,
    val properties: List<String>,
    val ignoreReferenceKeywords: List<String>,
    val isFallbackFilter: Boolean,
    val isInverted: Boolean,
    @Serializable(with = OffsetDateTimeSerializer::class)
    val createdAt: OffsetDateTime,
    @Serializable(with = OffsetDateTimeSerializer::class)
    val updatedAt: OffsetDateTime
)