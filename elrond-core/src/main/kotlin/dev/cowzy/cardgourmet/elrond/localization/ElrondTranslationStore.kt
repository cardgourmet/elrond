package dev.cowzy.cardgourmet.elrond.localization

import dev.cowzy.cardgourmet.chef.commons.model.GameType
import dev.cowzy.cardgourmet.elrond.database.ElrondFilter
import dev.cowzy.cardgourmet.elrond.database.ElrondTranslation
import dev.cowzy.cardgourmet.elrond.database.ElrondTranslationDetails
import dev.cowzy.cardgourmet.elrond.database.ElrondTranslationReferenceType
import dev.cowzy.kuery.query.selectAll
import java.sql.Connection

class ElrondTranslationStore {

    private data class Key(
        val type: ElrondTranslationReferenceType,
        val game: GameType?,
        val referenceId: String,
        val key: String?
    )

    private class Snapshot(
        val translations: Map<Key, ElrondTranslation>,
        val filterIds: Map<GameType, Map<String, String>>
    )

    @Volatile
    private var snapshot = Snapshot(emptyMap(), emptyMap())

    fun refresh(connection: Connection) {
        val translations = ElrondTranslation::class.selectAll(connection)
        val filters = ElrondFilter::class.selectAll(connection)

        this.snapshot = Snapshot(
            translations = translations.associateBy { Key(it.referenceType, it.game, it.referenceId, it.key) },
            filterIds = filters
                .groupBy { it.game }
                .mapValues { (_, list) -> list.associate { it.primaryKeyword to it.id.toString() } }
        )
    }

    fun find(
        type: ElrondTranslationReferenceType,
        game: GameType?,
        referenceId: String,
        locale: String,
        key: String? = null
    ): ElrondTranslationDetails? {
        val current = this.snapshot
        return listOfNotNull(
            game?.let { current.translations[Key(type, it, referenceId, key)] },
            current.translations[Key(type, null, referenceId, key)]
        ).firstNotNullOfOrNull { it.details(locale) }
    }

    fun filterId(game: GameType, primaryKeyword: String): String? = this.snapshot.filterIds[game]?.get(primaryKeyword)

    private fun ElrondTranslation.details(locale: String) = when (locale) {
        "de" -> de
        "en" -> en
        else -> null
    }

}