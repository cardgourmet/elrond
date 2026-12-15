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
    val displays: Map<UserLanguage, String> = emptyMap(),
) {
    fun translatedDisplay(locale: UserLanguage): String? = displays[locale] ?: displays[UserLanguage.ENGLISH]
}
