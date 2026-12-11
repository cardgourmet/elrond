package dev.cowzy.cardgourmet.elrond.descriptor

import dev.cowzy.cardgourmet.commons.i18n.LocalizationService
import dev.cowzy.cardgourmet.commons.i18n.UserLanguage
import dev.cowzy.cardgourmet.elrond.query.FilterLeafQueryExpression
import dev.cowzy.cardgourmet.elrond.query.PropertyQueryExpression
import dev.cowzy.cardgourmet.elrond.query.SearchQueryDistinctMode
import dev.cowzy.cardgourmet.elrond.query.ValueLeafQueryExpression

abstract class PropertyDescriptor(val propertyKey: String) {

    abstract suspend fun describe(
        expression: PropertyQueryExpression,
        negate: Boolean,
        locale: UserLanguage,
        i18n: LocalizationService,
        distinctMode: SearchQueryDistinctMode
    ): String

    fun getProperty(locale: UserLanguage, i18n: LocalizationService): String {
        return translatePhrase(locale, i18n, propertyKey)
    }

    suspend fun getValue(expression: PropertyQueryExpression, locale: UserLanguage, i18n: LocalizationService): String {
        return when (expression) {
            is ValueLeafQueryExpression -> {
                val translated = expression.providedValue?.resolvesTo?.translatedDisplay(locale)
                when {
                    translated != null -> "`$translated`"
                    else -> expression.property.valueDefinition.display(expression.value, i18n, locale)
                }
            }

            is FilterLeafQueryExpression -> {
                // Every case form, so the template can pick one, e.g. the German dative in "{1} = {2|2} ist".
                translatePhraseCases(locale, i18n, expression.otherProperty.descriptor.propertyKey)
            }
        }
    }

    companion object {

        const val CASE_SEPARATOR = "|"

        fun translatePhrase(locale: UserLanguage, i18n: LocalizationService, key: String): String {
            return emphasize(i18n.translate(locale, key).substringBefore(CASE_SEPARATOR))
        }

        fun translatePhraseCases(locale: UserLanguage, i18n: LocalizationService, key: String): String {
            return i18n.translate(locale, key).split(CASE_SEPARATOR).joinToString(CASE_SEPARATOR) { emphasize(it) }
        }

        private fun emphasize(phrase: String) = "_${phrase.trim()}_"

    }

}
