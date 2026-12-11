package dev.cowzy.cardgourmet.elrond.localization

import dev.cowzy.cardgourmet.chef.commons.model.GameType
import dev.cowzy.cardgourmet.commons.database.transaction.Connectable
import dev.cowzy.cardgourmet.commons.getSerialName
import dev.cowzy.cardgourmet.commons.i18n.LocalizationService
import dev.cowzy.cardgourmet.elrond.database.ElrondTranslationDetails
import dev.cowzy.cardgourmet.elrond.database.ElrondTranslationReferenceType

class ElrondLocalizationService(
    private val game: GameType,
    private val store: ElrondTranslationStore,
    private val fallback: LocalizationService,
) : LocalizationService {

    private class Reference(
        val type: ElrondTranslationReferenceType,
        val game: GameType?,
        val referenceId: String,
        val key: String? = null,
        val field: (ElrondTranslationDetails) -> String?,
    )

    override val connectables: List<Connectable<Any>> = emptyList()

    override fun translate(locale: String, key: String, parameters: List<Any?>): String {
        return tryTranslate(locale, key, parameters) ?: key
    }

    override fun tryTranslate(locale: String, key: String, parameters: List<Any?>): String? {
        val reference = parse(key) ?: return fallback.tryTranslate(locale, key, parameters)

        // Database in the requested locale, then the resource files (which fall back to en themselves),
        // then the database in en. Once a section is removed from the JSON files, the database en takes over.
        val text = reference.lookup(locale)
        if (text == null) {
            return fallback.tryTranslate(locale, key, parameters)
                ?: reference.lookup(FALLBACK_LOCALE)?.format(parameters)
        }

        return text.format(parameters)
    }

    /** Maps the keys the database owns; anything else returns null and goes to the resource files. */
    private fun parse(key: String): Reference? {
        val parts = key.split(".")
        if (parts.firstOrNull() != "query") return null

        return when {
            // query.property.<key>: shared key, prefer this service's game
            parts.size == 3 && parts[1] == "property" -> Reference(
                type = ElrondTranslationReferenceType.PROPERTY,
                game = game,
                referenceId = parts[2]
            ) { it.phrase }

            // query.<game>.property.<key>
            parts.size == 4 && parts[2] == "property" -> {
                val keyGame = parseGame(parts[1]) ?: return null
                Reference(ElrondTranslationReferenceType.PROPERTY, keyGame, parts[3]) { it.phrase }
            }

            // query.<game>.filter.<keyword>.title|description
            parts.size == 5 && parts[2] == "filter" -> {
                val keyGame = parseGame(parts[1]) ?: return null
                val filterId = store.filterId(keyGame, parts[3]) ?: return null
                when (parts[4]) {
                    "title" -> Reference(ElrondTranslationReferenceType.FILTER, null, filterId) { it.title }
                    "description" -> Reference(ElrondTranslationReferenceType.FILTER, null, filterId) { it.description }
                    else -> null
                }
            }

            // query.<game>.value.<type>.<input>, e.g. query.mtg.value.mtg_language.de
            parts.size >= 5 && parts[2] == "value" -> {
                val keyGame = parseGame(parts[1]) ?: return null
                Reference(ElrondTranslationReferenceType.VALUE, keyGame, parts[3], parts.drop(4).joinToString(".")) { it.title }
            }

            else -> null
        }
    }

    private fun parseGame(serialName: String) = GameType.values().firstOrNull { it.getSerialName() == serialName }

    private fun Reference.lookup(locale: String): String? = store.find(type, game, referenceId, locale, key)?.let(field)

    private fun String.format(parameters: List<Any?>): String {
        return PLACEHOLDER.replace(this) { match ->
            val parameter = parameters.getOrNull(match.groupValues[1].toInt() - 1)?.toString()
                ?: return@replace match.value
            val separator = match.groupValues[2].ifEmpty { null } ?: return@replace parameter
            val index = match.groupValues[3].toInt() - 1
            parameter.split(separator).getOrNull(index) ?: parameter
        }
    }

    private companion object {
        const val FALLBACK_LOCALE = "en"
        val PLACEHOLDER = Regex("\\{(\\d+)(?:(.)(\\d+))?}")
    }

}