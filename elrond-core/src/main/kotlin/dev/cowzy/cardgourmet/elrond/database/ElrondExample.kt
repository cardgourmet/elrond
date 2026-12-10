package dev.cowzy.cardgourmet.elrond.database

import dev.cowzy.cardgourmet.chef.commons.model.GameType
import dev.cowzy.cardgourmet.commons.OffsetDateTimeSerializer
import dev.cowzy.cardgourmet.commons.UUIDSerializer
import dev.cowzy.kuery.annnotation.BangerTable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.OffsetDateTime
import java.util.UUID

@Serializable
@BangerTable("elrond_examples")
data class ElrondExample(
    @Serializable(with = UUIDSerializer::class)
    val id: UUID,
    @Serializable(with = UUIDSerializer::class)
    val referenceId: UUID?,
    val referenceType: ElrondExampleReferenceType?,
    val game: GameType,
    val name: String,
    val query: String,
    val orderIndex: Int,
    @Serializable(with = OffsetDateTimeSerializer::class)
    val createdAt: OffsetDateTime,
    @Serializable(with = OffsetDateTimeSerializer::class)
    val updatedAt: OffsetDateTime
)

@Serializable
enum class ElrondExampleReferenceType {
    @SerialName("category") CATEGORY,
    @SerialName("filter") FILTER
}