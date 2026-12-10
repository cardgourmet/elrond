package dev.cowzy.cardgourmet.tcg.config.card.pcg

import dev.cowzy.cardgourmet.chef.commons.model.image.CardImage
import dev.cowzy.cardgourmet.chef.commons.model.image.CardImageColor
import dev.cowzy.cardgourmet.chef.commons.model.card.CardPrice
import dev.cowzy.cardgourmet.chef.commons.model.card.pcg.*
import dev.cowzy.cardgourmet.commons.database.game.GameType
import dev.cowzy.cardgourmet.chef.commons.model.set.pcg.PcgEra
import dev.cowzy.cardgourmet.chef.commons.model.set.pcg.PcgSet
import dev.cowzy.cardgourmet.chef.commons.model.set.pcg.PcgSetTranslation
import dev.cowzy.cardgourmet.chef.commons.model.set.pcg.PcgSetType
import dev.cowzy.cardgourmet.commons.getSerialName
import dev.cowzy.cardgourmet.commons.i18n.Strings
import dev.cowzy.cardgourmet.elrond.SearchQueryOperator
import dev.cowzy.cardgourmet.elrond.config.*
import dev.cowzy.cardgourmet.elrond.descriptor.AvailableInDescriptor
import dev.cowzy.cardgourmet.elrond.descriptor.SimplePropertyDescriptor
import dev.cowzy.cardgourmet.elrond.property.StringRegexProperty
import dev.cowzy.cardgourmet.elrond.values.autoArrayValues
import dev.cowzy.cardgourmet.elrond.values.autoValues
import dev.cowzy.cardgourmet.tcg.property.pcg.PcgRarityProperty
import dev.cowzy.cardgourmet.tcg.property.pcg.PcgStageProperty
import dev.cowzy.kuery.column.transformer.LocalDateColumnTransformer
import dev.cowzy.kuery.query.innerJoin
import dev.cowzy.kuery.query.leftJoin
import dev.cowzy.kuery.query.selectBuilder
import java.sql.Connection
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.reflect.KProperty1

private val propertyKeys = Strings.Query.Property
private val pcgPropertyKeys = Strings.Query.Pcg.Property

private fun getSetReleaseDates(dateColumn: KProperty1<*, *>, connection: Connection): Map<String, LocalDate> {
    return PcgSet::class.selectBuilder()
        .distinctOn(PcgSet::setCode)
        .select(PcgSet::setCode)
        .select(dateColumn)
        .get(connection) { row, index ->
            row.getString(index.getAndIncrement()) to LocalDateColumnTransformer.fromSql(row, index)
        }.mapNotNull { entry ->
            if (entry.first == null || entry.second == null) return@mapNotNull null
            entry.first to entry.second!!
        }.toMap()
}

private val getSetStartReleaseDates =
    { connection: Connection -> getSetReleaseDates(PcgSet::releaseStartDate, connection) }
private val getSetEndReleaseDates = { connection: Connection -> getSetReleaseDates(PcgSet::releaseEndDate, connection) }

private val getNames = { connection: Connection ->
    PcgCardTranslation::class.selectBuilder()
        .select(PcgCardTranslation::name)
        .select(PcgCardTranslation::language)
        .orderBy(PcgCardTranslation::name)
        .get(connection) { row, index ->
            val name = row.getString(index.getAndIncrement())
            val language = row.getString(index.getAndIncrement())
            language to name
        }.groupBy { it.first }.mapValues { it.value.associate { (_, name) -> name to name } }
}

private val getNameWordBank = { connection: Connection -> getNames(connection).toWordBank() }

fun QueryFilterBuilder.configureBasicPcgCardProperties() {
    val weaknessDescriptor = SimplePropertyDescriptor(
        Strings.Query.Pcg.Comparison.WeakAgainst.TRUE,
        Strings.Query.Pcg.Comparison.WeakAgainst.FALSE,
        propertyKey = propertyKeys.CARD
    )
    val resistanceDescriptor = SimplePropertyDescriptor(
        Strings.Query.Pcg.Comparison.ResistantAgainst.TRUE,
        Strings.Query.Pcg.Comparison.ResistantAgainst.FALSE,
        propertyKey = propertyKeys.CARD
    )

    simpleString(PcgCardTranslation::name, PcgCardTranslation::simpleName, propertyKeys.NAME) {
        valuesWithLanguage(getNames, { it }, "name") // TODO: { StringValue(it, true) }
        valuesWithLanguage(getNameWordBank, { it }, "name_part")
    }

    numericAndString(PcgPrint::collectorNumberValue, PcgPrint::collectorNumber, propertyKeys.COLLECTOR_NUMBER)

    numeric(PcgPrint::sortValue, pcgPropertyKeys.SORT_VALUE)

    property(PcgRarityProperty(valueProviderPool))

    exactString(PcgPrint::regulationMark, pcgPropertyKeys.REGULATION_MARK) {
        strict(true)
        autoValues(PcgPrint::regulationMark)
    }

    stringArrayAndCardinality(PcgPrint::illustrators, propertyKeys.ARTIST_COUNT, propertyKeys.ARTIST) {
        autoArrayValues(PcgPrint::illustrators, "artist", false)
    }

    enum<PcgLanguage>(
        PcgPrintTranslation::language,
        AvailableInDescriptor(propertyKeys.PRINT),
        "print_language",
        aliasResolver = { it.keys },
        display = { value, i18n, locale ->
            i18n.translate(locale, "${Strings.Query.Pcg.Languages.KEY}.${value.getSerialName()}")
        }
    )

    enum<PcgLanguage>(
        PcgCardTranslation::language,
        AvailableInDescriptor(propertyKeys.PRINT),
        "card_language",
        aliasResolver = { it.keys },
        display = { value, i18n, locale ->
            i18n.translate(locale, "${Strings.Query.Pcg.Languages.KEY}.${value.getSerialName()}")
        }
    )

    simpleString(PcgPrintTranslation::flavorText, PcgPrintTranslation::simpleFlavorText, propertyKeys.FLAVOR_TEXT)

    simpleString(PcgCardTranslation::text, PcgCardTranslation::simpleText, propertyKeys.TEXT)

    simpleString(PcgCardTranslation::reminderText, PcgCardTranslation::simpleReminderText, pcgPropertyKeys.RULE)

    numeric(PcgCard::hp, pcgPropertyKeys.HIT_POINTS)

    enum<PcgCardSuperType>(PcgCard::superType, pcgPropertyKeys.SUPERTYPE) { it.keys }
    stringArray(PcgCard::subTypes, pcgPropertyKeys.SUBTYPE) {
        strict(true)
        autoArrayValues(PcgCard::subTypes, "subtype", true)
    }
    enumArray(PcgCard::types, pcgPropertyKeys.ENERGY_TYPE) { it.keys }
    cardinality(PcgCard::types, pcgPropertyKeys.ENERGY_TYPE_COUNT)

    cardinality(PcgCard::subTypes, pcgPropertyKeys.SUBTYPE_COUNT)

    // Handles equality and stage ordering, superseding a plain enum property on evolution_stage.
    property(PcgStageProperty(valueProviderPool))

    string(PcgCard::evolvesFromName, pcgPropertyKeys.EVOLVES_FROM) {
        autoValues(PcgCard::evolvesFromName)
    }

    property(
        StringRegexProperty(
            PcgCardTranslation::text,
            { value, operator ->
                when (operator) {
                    SearchQueryOperator.CONTAINS -> "\\[(\\S+\\s)?\"[^\"]*$value[^\"]*\"(\\s\\S+)?]"
                    SearchQueryOperator.EQUALS -> "\\[(\\S+\\s)?\"$value\"(\\s\\S+)?]"
                    else -> value
                }
            },
            propertyKey = pcgPropertyKeys.ABILITY_NAME
        )
    )

    property(
        StringRegexProperty(
            PcgCardTranslation::text,
            { value, operator ->
                when (operator) {
                    SearchQueryOperator.CONTAINS -> "\\[(\\S+\\s)?\"[^\"]+\"\\s$value\\D?]"
                    SearchQueryOperator.EQUALS -> "\\[(\\S+\\s)?\"[^\"]+\"\\s$value]"
                    else -> value
                }
            }, // TODO: range checks
            propertyKey = pcgPropertyKeys.ATTACK_DAMAGE
        )
    )

    // TODO: custom property for value display/transform
    property(
        StringRegexProperty(
            PcgCardTranslation::text,
            { value, operator ->
                val values = Regex("(?:\\{(.)}|(.))").findAll(value).map {
                    it.groupValues[1].ifBlank { null } ?: it.groupValues[2]
                }.sortedBy { typeValue ->
                    val type = PcgType.values().find { it.keys.contains(typeValue.lowercase()) }
                    when (type) {
                        PcgType.COLORLESS -> Int.MAX_VALUE
                        else -> type?.ordinal ?: Int.MAX_VALUE
                    }
                }.joinToString("") { "\\{$it}" }

                when (operator) {
                    SearchQueryOperator.CONTAINS -> "\\[$values\\s\"[^\"]+\"(\\s\\S+)?]"
                    SearchQueryOperator.EQUALS -> "\\[\\S*$values\\S*\\s\"[^\"]+\"(\\s\\S+)?]"
                    else -> value
                }
            },
            propertyKey = pcgPropertyKeys.ATTACK_COST
        )
    )

    enumArrayAndCardinality(
        PcgCard::abilityTypes,
        pcgPropertyKeys.ABILITY_COUNT,
        pcgPropertyKeys.ABILITY_TYPE
    ) { it.keys }

    enumArrayAndCardinality(PcgCard::effectTypes, pcgPropertyKeys.EFFECT_COUNT, pcgPropertyKeys.EFFECT_TYPE) { it.keys }

    enumArrayAndCardinality(PcgCard::ruleTypes, pcgPropertyKeys.RULE_COUNT, pcgPropertyKeys.RULE_TYPE) { it.keys }

    enumArrayAndCardinality(
        PcgCard::weaknessTypes,
        pcgPropertyKeys.WEAKNESS_COUNT,
        weaknessDescriptor,
        "weakness_type"
    ) { it.keys }
    string(PcgCard::weaknessModifier, pcgPropertyKeys.WEAKNESS_MODIFIER)

    enumArrayAndCardinality(
        PcgCard::resistanceTypes,
        pcgPropertyKeys.RESISTANCE_COUNT,
        resistanceDescriptor,
        "resistance_type"
    ) { it.keys }
    string(PcgCard::resistanceModifier, pcgPropertyKeys.RESISTANCE_MODIFIER)

    numeric(PcgCard::retreatCosts, pcgPropertyKeys.RETREAT_COST)

    uuid(PcgSet::id, propertyKeys.SET_ID)
    string(PcgSet::setCode, propertyKeys.SET_CODE) {
        strict(true)
        autoValues(PcgSet::setCode)
    }
    string(PcgSetTranslation::name, propertyKeys.SET_NAME) { autoValues(PcgSetTranslation::name) }
    enum<PcgSetType>(PcgSet::type, propertyKeys.SET_TYPE)

    enum<PcgRegion>(PcgSet::region, pcgPropertyKeys.REGION) { it.aliases }
    numeric(PcgSet::printedPublicly, pcgPropertyKeys.PUBLIC_PRINT_COUNT)
    numeric(PcgSet::printedTotal, pcgPropertyKeys.TOTAL_PRINT_COUNT)
    date(PcgSet::releaseStartDate, pcgPropertyKeys.START_RELEASE_DATE) {
        values(getSetStartReleaseDates, { it.format(DateTimeFormatter.ISO_DATE) }, "set_code", merge = false)
    }

    year(PcgSet::releaseStartDate, pcgPropertyKeys.START_RELEASE_YEAR) {
        values(getSetStartReleaseDates, { it.year }, "set_code", merge = false)
    }

    date(PcgSet::releaseEndDate, pcgPropertyKeys.END_RELEASE_DATE) {
        values(getSetEndReleaseDates, { it.format(DateTimeFormatter.ISO_DATE) }, "set_code", merge = false)
    }

    year(PcgSet::releaseEndDate, pcgPropertyKeys.END_RELEASE_YEAR) {
        values(getSetEndReleaseDates, { it.year }, "set_code", merge = false)
    }

    uuid(PcgEra::id, pcgPropertyKeys.ERA_ID)
    string(PcgEra::name, pcgPropertyKeys.ERA_NAME) { autoValues(PcgEra::name) }

    uuid(PcgCard::id, propertyKeys.CARD_ID)
    uuid(PcgPrint::id, propertyKeys.PRINT_ID)

    enumArrayAndCardinality(PcgPrint::tags, propertyKeys.TAG_COUNT, propertyKeys.TAG) { it.keys }

    stringArray(CardImageColor::nearestColors, propertyKeys.ARTWORK_COLOR)

    // TODO: new/in
    // TODO: prints/sets (reprints)
}

private val tableDependencies = mapOf(
    PcgCard::class to TableDependency(PcgPrint::class) { builder, ctx ->
        builder.innerJoin(PcgCard::class) { it.whereColumn(ctx.resolve(PcgCard::id), ctx.resolve(PcgPrint::cardId)) }
    },
    PcgCardTranslation::class to TableDependency(PcgCard::class) { builder, ctx ->
        builder.innerJoin(PcgCardTranslation::class) {
            it.whereColumn(
                ctx.resolve(PcgCard::id),
                ctx.resolve(PcgCardTranslation::cardId)
            )
        }
    },
    PcgPrintTranslation::class to TableDependency(PcgPrint::class) { builder, ctx ->
        builder.leftJoin(PcgPrintTranslation::class) {
            it.whereColumn(
                ctx.resolve(PcgPrint::id),
                ctx.resolve(PcgPrintTranslation::printId)
            )
        }
    },
    PcgSet::class to TableDependency(PcgPrint::class) { builder, ctx ->
        builder.innerJoin(PcgSet::class) { it.whereColumn(ctx.resolve(PcgPrint::setId), ctx.resolve(PcgSet::id)) }
    },
    PcgSetTranslation::class to TableDependency(PcgSet::class) { builder, ctx ->
        builder.leftJoin(PcgSetTranslation::class) {
            it.whereColumn(
                ctx.resolve(PcgSet::id),
                ctx.resolve(PcgSetTranslation::setId)
            )
        }
    },
    PcgEra::class to TableDependency(PcgSet::class) { builder, ctx ->
        builder.innerJoin(PcgEra::class) { it.whereColumn(ctx.resolve(PcgEra::id), ctx.resolve(PcgSet::eraId)) }
    },
    CardPrice::class to TableDependency(PcgPrint::class) { builder, ctx ->
        builder.leftJoin(CardPrice::class) {
            it
                .whereColumn(ctx.resolve(PcgPrint::id), ctx.resolve(CardPrice::cardId))
                .where(
                    ctx.resolve(CardPrice::game),
                    "=",
                    GameType.POKEMON_CARD_GAME,
                    transformer = ctx.transformer(CardPrice::game),
                    placeholder = ctx.placeholder(CardPrice::game)
                )
        }
    },
    CardImage::class to TableDependency(PcgPrintTranslation::class) { builder, ctx ->
        builder.leftJoin(CardImage::class) {
            it.whereColumn(
                ctx.resolve(CardImage::printTranslationId),
                ctx.resolve(PcgPrintTranslation::id)
            )
        }
    },
    CardImageColor::class to TableDependency(PcgPrintTranslation::class) { builder, ctx ->
        builder.leftJoin(CardImageColor::class) {
            it
                .where(
                    ctx.resolve(CardImageColor::game),
                    "=",
                    GameType.POKEMON_CARD_GAME,
                    transformer = ctx.transformer(CardImageColor::game),
                    placeholder = ctx.placeholder(CardImageColor::game)
                )
                .whereColumn(ctx.resolve(CardImageColor::printTranslationId), ctx.resolve(PcgPrintTranslation::id))
        }
    }
)

val pcgBasicCardSearchQueryConfig = SearchQuerySqlConfig(
    baseTable = PcgPrint::class,
    tableDependencies = tableDependencies,
    customFields = mapOf(
        "printId" to CustomField(PcgPrint::id),
        "language" to CustomField(
            PcgPrintTranslation::language,
            PcgCardTranslation::language,
            PcgSetTranslation::language
        ),
    )
)
