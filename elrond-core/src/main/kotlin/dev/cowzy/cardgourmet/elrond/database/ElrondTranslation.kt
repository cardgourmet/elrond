package dev.cowzy.cardgourmet.elrond.database

import dev.cowzy.cardgourmet.chef.commons.model.GameType
import dev.cowzy.cardgourmet.commons.OffsetDateTimeSerializer
import dev.cowzy.kuery.annnotation.*
import kotlinx.serialization.*
import java.time.OffsetDateTime

@Serializable
@BangerTable("elrond_translations")
data class ElrondTranslation(
    val referenceId: String,
    val referenceType: ElrondTranslationReferenceType,
    val game: GameType?,
    val key: String?,
    val de: Map<String, String>?,
    val en: Map<String, String>?,
    @Serializable(with = OffsetDateTimeSerializer::class)
    val createdAt: OffsetDateTime,
    @Serializable(with = OffsetDateTimeSerializer::class)
    val updatedAt: OffsetDateTime
)

@Serializable
enum class ElrondTranslationReferenceType {
    @SerialName("category") CATEGORY,
    @SerialName("filter") FILTER,
    @SerialName("example") EXAMPLE,
    @SerialName("property") PROPERTY,
    @SerialName("value") VALUE
}
