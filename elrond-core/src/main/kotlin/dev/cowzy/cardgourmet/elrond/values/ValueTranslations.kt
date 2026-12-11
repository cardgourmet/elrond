package dev.cowzy.cardgourmet.elrond.values

import dev.cowzy.cardgourmet.commons.i18n.UserLanguage

/**
 * Translated displays of provided values, keyed by the value's type and input (e.g. `dlc_language` and `de`).
 *
 * Providers look them up whenever they load their values. The displays replace the value's display in query
 * explanations and autocomplete, and become aliases, so a query can use them in any locale.
 */
fun interface ValueTranslations {

    /** The displays per locale, empty when the value is not translated. */
    fun get(type: String, input: String): Map<UserLanguage, String>

    companion object {
        val NONE = ValueTranslations { _, _ -> emptyMap() }
    }

}
