package dev.cowzy.cardgourmet.elrond.database

import dev.cowzy.cardgourmet.chef.commons.model.GameType
import dev.cowzy.cardgourmet.commons.OffsetDateTimeSerializer
import dev.cowzy.cardgourmet.commons.UUIDSerializer
import dev.cowzy.kuery.annnotation.BangerTable
import kotlinx.serialization.Serializable
import java.time.OffsetDateTime
import java.util.UUID

@Serializable
@BangerTable("elrond_examples")
data class ElrondExample(
    @Serializable(with = UUIDSerializer::class)
    val id: UUID,
    val game: GameType,
    @Serializable(with = UUIDSerializer::class)
    val categoryId: UUID?,
    @Serializable(with = UUIDSerializer::class)
    val filterId: UUID?,
    val query: String,
    val orderIndex: Int,
    @Serializable(with = OffsetDateTimeSerializer::class)
    val createdAt: OffsetDateTime,
    @Serializable(with = OffsetDateTimeSerializer::class)
    val updatedAt: OffsetDateTime
)
