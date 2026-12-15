package dev.cowzy.cardgourmet.elrond.values

import dev.cowzy.cardgourmet.commons.i18n.UserLanguage

fun interface ValueTranslations {

    fun get(type: String, input: String): Map<UserLanguage, String>

    companion object {
        val NONE = ValueTranslations { _, _ -> emptyMap() }
    }

}
