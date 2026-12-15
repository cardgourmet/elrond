package dev.cowzy.cardgourmet.elrond.database

import dev.cowzy.cardgourmet.chef.commons.model.GameType
import dev.cowzy.cardgourmet.commons.OffsetDateTimeSerializer
import dev.cowzy.kuery.annnotation.*
import dev.cowzy.kuery.column.transformer.ObjectJsonColumnTransformer
import kotlinx.serialization.*
import java.time.OffsetDateTime

@Serializable
@BangerTable("elrond_translations")
data class ElrondTranslation(
    val referenceId: String,
    val referenceType: ElrondTranslationReferenceType,
    val game: GameType?,
    val key: String?,
    @BangerColumn(typeCast = "::jsonb", transformer = ElrondTranslationDetailsJsonColumnTransformer::class)
    val de: ElrondTranslationDetails?,
    @BangerColumn(typeCast = "::jsonb", transformer = ElrondTranslationDetailsJsonColumnTransformer::class)
    val en: ElrondTranslationDetails?,
    @Serializable(with = OffsetDateTimeSerializer::class)
    val createdAt: OffsetDateTime,
    @Serializable(with = OffsetDateTimeSerializer::class)
    val updatedAt: OffsetDateTime
)

@Serializable
data class ElrondTranslationDetails(
    val title: String? = null,
    val description: String? = null,
    val phrase: String? = null
)

@Serializable
enum class ElrondTranslationReferenceType {
    @SerialName("category") CATEGORY,
    @SerialName("filter") FILTER,
    @SerialName("example") EXAMPLE,
    @SerialName("property") PROPERTY,
    @SerialName("value") VALUE
}

class ElrondTranslationDetailsJsonColumnTransformer : ObjectJsonColumnTransformer<ElrondTranslationDetails>(
    serializer = ElrondTranslationDetails.serializer(),
    defaultValue = ElrondTranslationDetails()
)