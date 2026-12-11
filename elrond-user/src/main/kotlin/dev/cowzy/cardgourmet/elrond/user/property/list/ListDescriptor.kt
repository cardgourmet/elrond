package dev.cowzy.cardgourmet.elrond.user.property.list

import dev.cowzy.cardgourmet.commons.i18n.*
import dev.cowzy.cardgourmet.elrond.descriptor.*
import dev.cowzy.cardgourmet.elrond.query.*
import dev.cowzy.cardgourmet.tcg.config.card.*

class ListDescriptor(propertyKey: String) : PropertyDescriptor(propertyKey) {

    override suspend fun describe(
        expression: PropertyQueryExpression,
        negate: Boolean,
        locale: UserLanguage,
        i18n: LocalizationService,
        distinctMode: SearchQueryDistinctMode
    ): String {
        if (expression !is ValueLeafQueryExpression) throw IllegalArgumentException("Unsupported expression type: ${expression::class.simpleName}")

        val negated = if (negate) !expression.negate else expression.negate

        val value = when {
            expression.value is ListDetails && (expression.value as ListDetails).username != null -> {
                i18n.translate(
                    locale,
                    "query.user.list.with_user",
                    "`${(expression.value as ListDetails).name}`",
                    "`@${(expression.value as ListDetails).username}`"
                )
            }
            else -> i18n.translate(
                locale,
                "query.user.list.without_user",
                "`${(expression.value as? ListDetails)?.name ?: expression.value.toString()}`"
            )
        }

        val subjectKey = when (distinctMode) {
            TcgCardSearchQueryDistinctMode.UNIQUE_CARDS, TcgCardSearchQueryDistinctMode.UNIQUE_FACES -> Strings.Query.Property.CARD
            else -> Strings.Query.Property.PRINT
        }

        return when (negated) {
            true -> i18n.translate(locale, "query.comparison.contained_in.false", translatePhrase(locale, i18n, subjectKey), value)
            false -> i18n.translate(locale, "query.comparison.contained_in.true", translatePhrase(locale, i18n, subjectKey), value)
        }
    }

}