package dev.cowzy.cardgourmet.elrond.values

import dev.cowzy.cardgourmet.commons.i18n.UserLanguage
import dev.cowzy.cardgourmet.elrond.SearchQueryOperator

data class ProvidedValue<T : Any>(
    var input: String,
    val resolvesTo: ResolvedValue<T>,
    val aliases: MutableSet<String>,
    val type: String,
    val languages: MutableSet<String>,
)

data class ResolvedValue<T : Any>(
    val display: String,
    val value: T,
    val operator: SearchQueryOperator?,
    /** Translated displays per UI locale, see [ValueTranslations]. Empty when the value is not translated. */
    val displays: Map<UserLanguage, String> = emptyMap(),
) {

    /** The translated display in the locale, else in English, else null. */
    fun translatedDisplay(locale: UserLanguage): String? {
        return displays[locale] ?: displays[UserLanguage.ENGLISH]
    }

}
