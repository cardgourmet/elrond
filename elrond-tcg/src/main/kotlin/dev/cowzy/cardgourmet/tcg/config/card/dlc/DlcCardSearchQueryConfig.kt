package dev.cowzy.cardgourmet.tcg.config.card.dlc

import dev.cowzy.cardgourmet.chef.commons.model.image.CardImage
import dev.cowzy.cardgourmet.chef.commons.model.image.CardImageColor
import dev.cowzy.cardgourmet.chef.commons.model.card.CardPrice
import dev.cowzy.cardgourmet.chef.commons.model.card.dlc.*
import dev.cowzy.cardgourmet.commons.database.game.GameType
import dev.cowzy.cardgourmet.chef.commons.model.set.dlc.DlcFranchise
import dev.cowzy.cardgourmet.chef.commons.model.set.dlc.DlcSet
import dev.cowzy.cardgourmet.commons.getSerialName
import dev.cowzy.cardgourmet.commons.i18n.Strings
import dev.cowzy.cardgourmet.elrond.SearchQueryOperator
import dev.cowzy.cardgourmet.elrond.config.*
import dev.cowzy.cardgourmet.elrond.descriptor.AvailableInDescriptor
import dev.cowzy.cardgourmet.elrond.descriptor.SimplePropertyDescriptor
import dev.cowzy.cardgourmet.elrond.property.StaticColumnProperty
import dev.cowzy.cardgourmet.elrond.property.StringRegexProperty
import dev.cowzy.cardgourmet.elrond.values.autoValues
import dev.cowzy.cardgourmet.tcg.property.dlc.DlcRarityProperty
import dev.cowzy.kuery.column.transformer.LocalDateColumnTransformer
import dev.cowzy.kuery.query.innerJoin
import dev.cowzy.kuery.query.leftJoin
import dev.cowzy.kuery.query.selectBuilder
import java.sql.Connection
import java.time.format.DateTimeFormatter

val dlcSetCodeMappings = mapOf("promo" to "P1", "tfc" to "1", "rof" to "2", "ink" to "3", "urs" to "4")

private val propertyKeys = Strings.Query.Property
private val dlcPropertyKeys = Strings.Query.Dlc.Property

private val getSetReleaseDates = { connection: Connection ->
    DlcSet::class.selectBuilder()
        .distinctOn(DlcSet::code)
        .select(DlcSet::code)
        .select(DlcSet::releaseDate)
        .get(connection) { row, index ->
            row.getString(index.getAndIncrement()) to LocalDateColumnTransformer.fromSql(row, index)!!
        }.toMap()
}

private val getSetMarketReleaseDates = { connection: Connection ->
    DlcSet::class.selectBuilder()
        .distinctOn(DlcSet::code)
        .select(DlcSet::code)
        .select(DlcSet::marketReleaseDate)
        .get(connection) { row, index ->
            row.getString(index.getAndIncrement()) to LocalDateColumnTransformer.fromSql(row, index)!!
        }.toMap()
}

private val getNames = { connection: Connection ->
    DlcCardTranslation::class.selectBuilder()
        .select(DlcCardTranslation::name)
        .select(DlcCardTranslation::language)
        .orderBy(DlcCardTranslation::name)
        .get(connection) { row, index ->
            val name = row.getString(index.getAndIncrement())
            val language = row.getString(index.getAndIncrement())
            language to name
        }.groupBy { it.first }.mapValues { it.value.associate { (_, name) -> name to name } }
}

private val getNameWordBank = { connection: Connection -> getNames(connection).toWordBank() }

fun QueryFilterBuilder.configureBasicDlcCardProperties() {
    simpleString(DlcCardTranslation::name, DlcCardTranslation::simpleName, propertyKeys.NAME) {
        valuesWithLanguage(getNames, { it }, "name") // TODO: { StringValue(it, true) }
        valuesWithLanguage(getNameWordBank, { it }, "name_part")
    }

    numeric(DlcCard::cost, dlcPropertyKeys.COST)

    enumArrayAndCardinality(DlcCard::inkTypes, dlcPropertyKeys.INK_TYPE_COUNT, dlcPropertyKeys.INK_TYPE) {
        listOf(it.getSerialName())
    }

    numeric(DlcCard::strength, dlcPropertyKeys.STRENGTH)

    numeric(DlcCard::willpower, dlcPropertyKeys.WILLPOWER)

    numeric(DlcCard::moveCost, dlcPropertyKeys.MOVE_COST)

    numeric(DlcCard::loreValue, dlcPropertyKeys.LORE)

    enum<DlcLanguage>(
        DlcPrintTranslation::language,
        AvailableInDescriptor(propertyKeys.PRINT),
        "print_language",
        display = { value, i18n, locale ->
            i18n.translate(locale, "${Strings.Query.Dlc.Language.KEY}.${value.getSerialName()}")
        })

    enum<DlcLanguage>(
        DlcCardTranslation::language,
        AvailableInDescriptor(propertyKeys.CARD),
        "card_language",
        display = { value, i18n, locale ->
            i18n.translate(locale, "${Strings.Query.Dlc.Language.KEY}.${value.getSerialName()}")
        })

    stringArrayAndCardinality(DlcCard::keywords, propertyKeys.KEYWORD_COUNT, propertyKeys.KEYWORD)

    stringArrayAndCardinality(
        DlcCard::classifications,
        dlcPropertyKeys.CLASSIFICATION_COUNT,
        dlcPropertyKeys.CLASSIFICATION
    )

    string(DlcCard::type, dlcPropertyKeys.TYPE) {
        strict(true)
        autoValues(DlcCard::type, autoAlias = true)
    }

    date(DlcSet::releaseDate, propertyKey = propertyKeys.RELEASE_DATE) {
        values(getSetReleaseDates, { it.format(DateTimeFormatter.ISO_DATE) }, "set_code", merge = false)
    }

    year(DlcSet::releaseDate, propertyKey = propertyKeys.RELEASE_YEAR) {
        values(getSetReleaseDates, { it.year }, "set_code", merge = false)
    }

    date(DlcSet::marketReleaseDate, propertyKey = dlcPropertyKeys.MARKET_RELEASE_DATE) {
        values(getSetMarketReleaseDates, { it.format(DateTimeFormatter.ISO_DATE) }, "set_code", merge = false)
    }

    year(DlcSet::marketReleaseDate, propertyKey = dlcPropertyKeys.MARKET_RELEASE_YEAR) {
        values(getSetMarketReleaseDates, { it.year }, "set_code", merge = false)
    }

    string(DlcPrint::artist, propertyKeys.ARTIST)

    uuid(DlcSet::id, propertyKeys.SET_ID)
    string(DlcSet::code, propertyKeys.SET_CODE) {
        strict(true)
        autoValues(DlcSet::code)
        values(dlcSetCodeMappings, "set_code")
    }
    string(DlcSet::name, propertyKeys.SET_NAME) { autoValues(DlcSet::name) }

    numericAndString(DlcPrint::collectorNumberValue, DlcPrint::collectorNumber, propertyKeys.COLLECTOR_NUMBER)

    simpleString(DlcCardTranslation::title, DlcCardTranslation::simpleTitle, dlcPropertyKeys.TITLE) {
        autoValues(DlcCardTranslation::title)
    }

    simpleString(DlcCardTranslation::text, DlcCardTranslation::simpleText, propertyKeys.TEXT)

    property(
        StringRegexProperty(
            DlcCardTranslation::text,
            { value, operator ->
                when (operator) {
                    SearchQueryOperator.CONTAINS -> "\\[\"[^\"]*$value[^\"]*\"]"
                    SearchQueryOperator.EQUALS -> "\\[\"$value\"]"
                    else -> value
                }
            },
            propertyKey = dlcPropertyKeys.ABILITY_NAME
        )
    )

    simpleString(DlcCardTranslation::fullText, DlcCardTranslation::simpleFullText, propertyKeys.TEXT_WITH_REMINDERS)

    simpleString(DlcPrintTranslation::flavorText, DlcPrintTranslation::simpleFlavorText, propertyKeys.FLAVOR_TEXT)

    exactString(DlcPrint::separator, dlcPropertyKeys.SEPARATOR) {
        strict(true)
        autoValues(DlcPrint::separator, autoAlias = true)
    }

    uuid(DlcCard::franchiseId, dlcPropertyKeys.FRANCHISE_ID)
    exactString(DlcFranchise::slug, dlcPropertyKeys.FRANCHISE_SLUG) {
        strict(true)
        autoValues(DlcFranchise::slug)
    }
    string(DlcFranchise::name, dlcPropertyKeys.FRANCHISE_NAME) { autoValues(DlcFranchise::name) }

    property(
        StaticColumnProperty(
            DlcCard::inkwell,
            descriptor = SimplePropertyDescriptor(Strings.Query.Dlc.Comparison.IsInkwell.KEY, propertyKeys.PRINT),
            key = "is_inkwell"
        )
    )

    uuid(DlcPrint::id, propertyKeys.PRINT_ID)

    uuid(DlcCard::id, propertyKeys.CARD_ID)

    property(DlcRarityProperty(valueProviderPool))

    stringArray(CardImageColor::nearestColors, propertyKeys.ARTWORK_COLOR)

    // TODO: new/in
    // TODO: rarity
    // TODO: prints/sets (reprints)
    // TODO: new/in
}

private val tableDependencies = mapOf(
    DlcCard::class to TableDependency(DlcPrint::class) { builder, ctx ->
        builder.innerJoin(DlcCard::class) { it.whereColumn(ctx.resolve(DlcCard::id), ctx.resolve(DlcPrint::cardId)) }
    },
    DlcCardTranslation::class to TableDependency(DlcCard::class) { builder, ctx ->
        builder.innerJoin(DlcCardTranslation::class) {
            it.whereColumn(
                ctx.resolve(DlcCard::id),
                ctx.resolve(DlcCardTranslation::cardId)
            )
        }
    },
    DlcPrintTranslation::class to TableDependency(DlcPrint::class) { builder, ctx ->
        builder.leftJoin(DlcPrintTranslation::class) {
            it.whereColumn(
                ctx.resolve(DlcPrint::id),
                ctx.resolve(DlcPrintTranslation::printId)
            )
        }
    },
    DlcPrintIdentifier::class to TableDependency(DlcPrint::class) { builder, ctx ->
        builder.innerJoin(DlcPrintIdentifier::class) {
            it.whereColumn(
                ctx.resolve(DlcPrint::id),
                ctx.resolve(DlcPrintIdentifier::printId)
            )
        }
    },
    DlcSet::class to TableDependency(DlcPrint::class) { builder, ctx ->
        builder.innerJoin(DlcSet::class) { it.whereColumn(ctx.resolve(DlcPrint::setId), ctx.resolve(DlcSet::id)) }
    },
    DlcFranchise::class to TableDependency(DlcCard::class) { builder, ctx ->
        builder.leftJoin(DlcFranchise::class) {
            it.whereColumn(
                ctx.resolve(DlcCard::franchiseId),
                ctx.resolve(DlcFranchise::id)
            )
        }
    },
    CardPrice::class to TableDependency(DlcPrint::class) { builder, ctx ->
        builder.leftJoin(CardPrice::class) {
            it
                .whereColumn(ctx.resolve(DlcPrint::id), ctx.resolve(CardPrice::cardId))
                .where(
                    ctx.resolve(CardPrice::game),
                    "=",
                    GameType.DISNEY_LORCANA,
                    transformer = ctx.transformer(CardPrice::game),
                    placeholder = ctx.placeholder(CardPrice::game)
                )
        }
    },
    CardImage::class to TableDependency(DlcPrintTranslation::class) { builder, ctx ->
        builder.leftJoin(CardImage::class) {
            it.whereColumn(
                ctx.resolve(CardImage::printTranslationId),
                ctx.resolve(DlcPrintTranslation::id)
            )
        }
    },
    CardImageColor::class to TableDependency(DlcPrintTranslation::class) { builder, ctx ->
        builder.leftJoin(CardImageColor::class) {
            it
                .where(
                    ctx.resolve(CardImageColor::game),
                    "=",
                    GameType.DISNEY_LORCANA,
                    transformer = ctx.transformer(CardImageColor::game),
                    placeholder = ctx.placeholder(CardImageColor::game)
                )
                .whereColumn(ctx.resolve(CardImageColor::printTranslationId), ctx.resolve(DlcPrintTranslation::id))
        }
    }
)

val dlcBasicCardSearchQueryConfig = SearchQuerySqlConfig(
    baseTable = DlcPrint::class,
    tableDependencies = tableDependencies,
    customFields = mapOf(
        "printId" to CustomField(DlcPrint::id),
        "language" to CustomField(DlcPrintTranslation::language, DlcCardTranslation::language),
    )
)
