package dev.cowzy.cardgourmet.tcg.config.card.mtg

import dev.cowzy.cardgourmet.chef.commons.model.image.CardImage
import dev.cowzy.cardgourmet.chef.commons.model.image.CardImageColor
import dev.cowzy.cardgourmet.commons.*
import dev.cowzy.cardgourmet.chef.commons.model.card.CardPrice
import dev.cowzy.cardgourmet.chef.commons.model.card.mtg.*
import dev.cowzy.cardgourmet.commons.database.deck.MtgFormat
import dev.cowzy.cardgourmet.commons.database.game.GameType
import dev.cowzy.cardgourmet.chef.commons.model.set.mtg.MtgBlock
import dev.cowzy.cardgourmet.chef.commons.model.set.mtg.MtgSet
import dev.cowzy.cardgourmet.commons.i18n.Strings
import dev.cowzy.cardgourmet.elrond.SearchQueryOperator
import dev.cowzy.cardgourmet.elrond.StringValue
import dev.cowzy.cardgourmet.elrond.config.*
import dev.cowzy.cardgourmet.elrond.descriptor.AvailableInDescriptor
import dev.cowzy.cardgourmet.elrond.descriptor.NumericDescriptor
import dev.cowzy.cardgourmet.elrond.values.ValueProviderBuilder
import dev.cowzy.cardgourmet.elrond.values.autoArrayValues
import dev.cowzy.cardgourmet.elrond.values.autoValues
import dev.cowzy.cardgourmet.tcg.descriptor.mtg.FormatDescriptor
import dev.cowzy.cardgourmet.tcg.descriptor.mtg.ManaColorsDescriptor
import dev.cowzy.cardgourmet.tcg.descriptor.mtg.ReprintDescriptor
import dev.cowzy.cardgourmet.tcg.descriptor.mtg.ReprintNewDescriptor
import dev.cowzy.cardgourmet.tcg.property.mtg.*
import dev.cowzy.kuery.query.QueryBuilder
import dev.cowzy.kuery.query.innerJoin
import dev.cowzy.kuery.query.leftJoin
import dev.cowzy.kuery.query.selectBuilder
import dev.cowzy.kuery.reflection.parse
import java.sql.Connection
import java.time.format.DateTimeFormatter

val manaCardinalityMappings = mapOf(
    "monocolor" to (1 to SearchQueryOperator.EQUALS),
    "bicolor" to (2 to SearchQueryOperator.EQUALS),
    "dualcolor" to (2 to SearchQueryOperator.EQUALS),
    "tricolor" to (3 to SearchQueryOperator.EQUALS),
    "quadcolor" to (4 to SearchQueryOperator.EQUALS),
    "omnicolor" to (5 to SearchQueryOperator.EQUALS),
    "multicolor" to (2 to SearchQueryOperator.GREATER_THAN_OR_EQUALS),
    "none" to (0 to SearchQueryOperator.EQUALS),
    "any" to (1 to SearchQueryOperator.GREATER_THAN_OR_EQUALS)
)

val manaCardinalityMappingsWithColorless = manaCardinalityMappings + mapOf(
    "colorless" to (0 to SearchQueryOperator.EQUALS),
    "c" to (0 to SearchQueryOperator.EQUALS)
)

val mtgLayoutMappings = mapOf(
    "art" to "art_series",
    "modal" to "modal_dfc",
    "dft" to "double_faced_token",
    "reversible" to "reversible_card"
)

val mtgPropertyMappings = mapOf(
    "alchemy" to "arena",
    "story_spotlight" to "spotlight",
    "storyspotlight" to "spotlight",
    "dfc" to "double_faced_card",
)

val mtgMediumMappings = mapOf("online" to "mtgo")
val mtgFinishMappings = mapOf("foil" to "traditional_foil")
val mtgSetCodeMappings = mapOf("PLIST" to "PLST", "ULIST" to "ULST")

private val propertyKeys = Strings.Query.Property
private val mtgPropertyKeys = Strings.Query.Mtg.Property

private val getSetReleaseDates = { connection: Connection ->
    MtgSet::class.selectBuilder()
        .distinctOn(MtgSet::code)
        .select(MtgSet::code)
        .select(MtgSet::releaseDate)
        .get(connection) { row, index ->
            val setCode = MtgSet::code.parse(row, index)
            val date = MtgSet::releaseDate.parse(row, index)
            setCode to date
        }.toMap()
}

private val getNames = { connection: Connection ->
    QueryBuilder.selectBuilder("mtg.search_names")
        .distinct()
        .select("mtg.search_names.name")
        .select("mtg.search_names.language")
        .orderBy("mtg.search_names.name")
        .get(connection) { row, index ->
            val name = row.getString(index.getAndIncrement())
            val language = row.getString(index.getAndIncrement())
            language to name
        }.groupBy { it.first }.mapValues { it.value.associate { (_, name) -> name to name } }
}

private val getNameWordBank = { connection: Connection -> getNames(connection).toWordBank() }

private fun ValueProviderBuilder<List<ManaValue>>.manaValues() {
    enumValues<MtgManaType>(
        "color",
        findKeywords = { listOf(it.symbol.lowercase()) },
        transform = { listOf(ConcreteManaValue(it)) }
    )

    enumValues<MtgManaColorNicknames>(
        "color_nickname",
        transform = { it.colors.map(::ConcreteManaValue) }
    )

    values(mapOf("all" to MtgManaType.colors.map(::ConcreteManaValue)), "string")
}

fun QueryFilterBuilder.configureBasicMtgCardProperties() {
    property(MtgNameProperty()) {
        valuesWithLanguage(getNames, { StringValue(it, true) }, "name")
        valuesWithLanguage(getNameWordBank, { StringValue(it.toSimpleString(), false) }, "name_part")
    }

    numeric(MtgCardFace::manaValue, mtgPropertyKeys.MANA_VALUE)
    property(MtgManaDisplayProperty())
    property(MtgDevotionProperty())

    cardinality(MtgCardFace::colors, mtgPropertyKeys.COLOR_COUNT, manaCardinalityMappingsWithColorless)
    property(
        MtgManaArrayColumnProperty(
            MtgCardFace::colors,
            descriptor = ManaColorsDescriptor(
                mtgPropertyKeys.MANA_COLORS,
                mapContainsTo = SearchQueryOperator.GREATER_THAN_OR_EQUALS
            )
        )
    ) {
        transform { items -> items.joinToString("") { ManaDisplay(it).toString() } }
        manaValues()
    }

    cardinality(
        MtgCardFace::producesMana,
        mtgPropertyKeys.PRODUCED_MANA_COUNT,
        manaCardinalityMappings,
        distinctValues = true
    )
    property(
        MtgManaArrayColumnProperty(
            MtgCardFace::producesMana,
            descriptor = NumericDescriptor(
                mtgPropertyKeys.PRODUCED_MANA,
                mapContainsTo = SearchQueryOperator.GREATER_THAN_OR_EQUALS
            )
        )
    ) {
        transform { items -> items.joinToString("") { ManaDisplay(it).toString() } }
        manaValues()
    }

    cardinality(MtgCard::colorIdentity, mtgPropertyKeys.COLOR_IDENTITY_COUNT, manaCardinalityMappingsWithColorless)
    property(
        MtgManaArrayColumnProperty(
            MtgCard::colorIdentity,
            true,
            NumericDescriptor(
                mtgPropertyKeys.COLOR_IDENTITY,
                mapContainsTo = SearchQueryOperator.LESS_THAN_OR_EQUALS
            )
        )
    ) {
        transform { items -> items.joinToString("") { ManaDisplay(it).toString() } }
        manaValues()
    }

    cardinality(
        MtgCardFace::colorIndicator,
        mtgPropertyKeys.COLOR_INDICATOR_COUNT,
        manaCardinalityMappingsWithColorless
    )
    property(
        MtgManaArrayColumnProperty(
            MtgCardFace::colorIndicator,
            descriptor = NumericDescriptor(
                mtgPropertyKeys.COLOR_INDICATOR,
                mapContainsTo = SearchQueryOperator.GREATER_THAN_OR_EQUALS
            )
        )
    ) {
        transform { items -> items.joinToString("") { ManaDisplay(it).toString() } }
        manaValues()
    }

    numericAndString(MtgCardFace::powerValue, MtgCardFace::powerDisplay, mtgPropertyKeys.POWER)

    numericAndString(MtgCardFace::toughnessValue, MtgCardFace::toughnessDisplay, mtgPropertyKeys.TOUGHNESS)

    numericAndString(MtgCardFace::loyaltyValue, MtgCardFace::loyaltyDisplay, mtgPropertyKeys.LOYALTY)

    numericAndString(MtgCardFace::defenseValue, MtgCardFace::defenseDisplay, mtgPropertyKeys.DEFENSE)

    numeric(
        MtgCardFace::powerValue,
        MtgCardFace::toughnessValue,
        propertyKey = mtgPropertyKeys.COMBINED_POWER_TOUGHNESS
    )

    numeric(MtgCard::faceCount, propertyKeys.FACE_COUNT)
    numeric(MtgCardFace::index, propertyKeys.FACE_NUMBER, 1.0)

    year(MtgPrint::releaseDate, propertyKeys.RELEASE_YEAR) {
        values(getSetReleaseDates, { it.year }, "set_code", merge = false)
    }

    date(MtgPrint::releaseDate, propertyKeys.RELEASE_DATE) {
        values(getSetReleaseDates, { it.format(DateTimeFormatter.ISO_DATE) }, "set_code", merge = false)
    }

    property(MtgPrintCountProperty())
    property(MtgPaperPrintCountProperty())
    property(MtgSetCountProperty())
    property(MtgPaperSetCountProperty())

    stringArrayAndCardinality(MtgPrint::finishes, propertyKeys.FINISH_COUNT, propertyKeys.FINISH) {
        strict(true)
        autoArrayValues(MtgPrint::finishes, "finish", true)
        values(mtgFinishMappings, "finish")
    }
    stringArrayAndCardinality(MtgPrint::watermarks, mtgPropertyKeys.WATERMARK_COUNT, mtgPropertyKeys.WATERMARK)

    stringArrayAndCardinality(MtgCard::keywords, propertyKeys.KEYWORD_COUNT, propertyKeys.KEYWORD)

    stringArrayAndCardinality(MtgPrintFace::mechanicTags, propertyKeys.MECHANIC_COUNT, propertyKeys.MECHANIC) {
        strict(true)
        autoArrayValues(MtgPrintFace::mechanicTags, "mechanic", true)
    }

    stringArrayAndCardinality(MtgPrintFace::propertyTags, propertyKeys.PROPERTY_COUNT, propertyKeys.PROPERTY) {
        strict(true)
        autoArrayValues(MtgPrintFace::propertyTags, "property", true)
        values(mtgPropertyMappings, "property")
    }

    stringArrayAndCardinality(MtgPrintFace::artTags, propertyKeys.ART_TAGS_COUNT, propertyKeys.ART_TAGS)

    stringArrayAndCardinality(
        MtgPrint::formatsLegal, mtgPropertyKeys.LEGAL_FORMATS_COUNT, FormatDescriptor(
            FormatDescriptor.Type.LEGAL
        ), "legal_format"
    ) {
        strict(true)
        enumValues<MtgFormat>("format", transform = { it.getSerialName() })
    }

    stringArrayAndCardinality(
        MtgPrint::formatsRestricted, mtgPropertyKeys.RESTRICTED_FORMATS_COUNT, FormatDescriptor(
            FormatDescriptor.Type.RESTRICTED
        ), "restricted_format"
    ) {
        strict(true)
        enumValues<MtgFormat>("format", transform = { it.getSerialName() })
    }

    stringArrayAndCardinality(
        MtgPrint::formatsBanned, mtgPropertyKeys.BANNED_FORMATS_COUNT, FormatDescriptor(
            FormatDescriptor.Type.BANNED
        ), "banned_format"
    ) {
        strict(true)
        enumValues<MtgFormat>("format", transform = { it.getSerialName() })
    }

    stringArrayAndCardinality(MtgPrint::mediums, propertyKeys.MEDIUM_COUNT, propertyKeys.MEDIUM) {
        strict(true)
        enumValues<MtgMedium>("medium", findKeywords = { it.keys }, transform = { it.getSerialName() })
        values(mtgMediumMappings, "medium")
    }

    stringArray(MtgPrint::reprintNew, ReprintNewDescriptor(), "reprint_new")

    stringArray(MtgCard::reprintIn, ReprintDescriptor(ReprintDescriptor.Mode.REPRINT_IN), "reprint_in")

    stringArrayAndCardinality(MtgPrint::promoTypes, mtgPropertyKeys.PROMO_TYPE_COUNT, mtgPropertyKeys.PROMO_TYPE)

    uuid(MtgSet::id, propertyKeys.SET_ID)
    string(MtgSet::code, propertyKeys.SET_CODE) {
        strict(true)
        autoValues(MtgSet::code, "set_code")
        values(mtgSetCodeMappings, "set_code")
    }
    string(MtgSet::name, propertyKeys.SET_NAME) { autoValues(MtgSet::name, "set_name") }
    exactString(MtgSet::type, mtgPropertyKeys.SET_TYPE) { autoValues(MtgSet::type, "set_type") }

    exactString(MtgCard::layout, mtgPropertyKeys.LAYOUT) {
        autoValues(MtgCard::layout, "layout", autoAlias = true)
        values(mtgLayoutMappings, "layout")
    }
    cardinality(
        MtgCardFace::types,
        MtgCardFace::superTypes,
        MtgCardFace::subTypes,
        propertyKey = mtgPropertyKeys.TYPE_COUNT
    )
    stringArray(MtgCardFace::types, mtgPropertyKeys.TYPE)
    stringArray(MtgCardFace::superTypes, mtgPropertyKeys.SUPER_TYPE)
    stringArray(MtgCardFace::subTypes, mtgPropertyKeys.SUB_TYPE)
    simpleString(
        MtgCardFaceTranslation::typeLine,
        MtgCardFaceTranslation::simpleTypeLine,
        mtgPropertyKeys.TYPE_LINE
    )
    // type_count above counts types, supertypes and subtypes combined; this one counts base types only.
    cardinality(MtgCardFace::types, mtgPropertyKeys.TYPE_COUNT, key = "base_type_count")

    cardinality(MtgCardFace::superTypes, mtgPropertyKeys.SUPER_TYPE_COUNT)

    cardinality(MtgCardFace::subTypes, mtgPropertyKeys.SUB_TYPE_COUNT)

    simpleString(MtgCardFaceTranslation::oracleText, MtgCardFaceTranslation::simpleOracleText, propertyKeys.TEXT)

    simpleString(
        MtgCardFaceTranslation::fullOracleText,
        MtgCardFaceTranslation::simpleFullOracleText,
        propertyKeys.TEXT_WITH_REMINDERS
    )

    simpleString(
        MtgPrintFaceTranslation::flavorName,
        simpleColumn = MtgPrintFaceTranslation::simpleFlavorName,
        mtgPropertyKeys.FLAVOR_NAME
    )

    simpleString(
        MtgPrintFaceTranslation::flavorText,
        MtgPrintFaceTranslation::simpleFlavorText,
        propertyKeys.FLAVOR_TEXT
    )

    stringArray(MtgPrint::frameEffects, mtgPropertyKeys.FRAME_EFFECT)
    exactString(MtgPrint::frame, mtgPropertyKeys.FRAME) {
        strict(true)
        autoValues(MtgPrint::frame)
    }

    cardinality(MtgPrint::frameEffects, mtgPropertyKeys.FRAME_EFFECT_COUNT)

    exactString(MtgPrint::stamp, mtgPropertyKeys.STAMP) {
        strict(true)
        autoValues(MtgPrint::stamp)
    }

    exactString(MtgPrint::border, mtgPropertyKeys.BORDER) {
        strict(true)
        autoValues(MtgPrint::border)
    }

    string(MtgPrint::artist, propertyKeys.ARTIST)

    numericAndString(MtgPrint::collectorNumberValue, MtgPrint::collectorNumber, propertyKeys.COLLECTOR_NUMBER)

    property(MtgRarityProperty(valueProviderPool))

    enum<MtgLanguage>(
        MtgPrintFaceTranslation::language,
        AvailableInDescriptor(propertyKeys.PRINT),
        "print_language",
        aliasResolver = { it.keys },
        display = { value, i18n, locale ->
            i18n.translate(locale, "${Strings.Query.Mtg.Language.KEY}.${value.getSerialName()}")
        }
    )

    enum<MtgLanguage>(
        MtgCardFaceTranslation::language,
        AvailableInDescriptor(propertyKeys.CARD),
        "card_language",
        display = { value, i18n, locale ->
            i18n.translate(locale, "${Strings.Query.Dlc.Language.KEY}.${value.getSerialName()}")
        })

    numeric(MtgPrintPrice::priceEur, propertyKeys.PRICE_EUR)
    numeric(MtgPrintPrice::priceUsd, propertyKeys.PRICE_USD)
    numeric(MtgPrintPrice::priceTix, propertyKeys.PRICE_TIX)

    numeric(MtgCard::edhrecRank, mtgPropertyKeys.EDHREC_RANK)

    uuid(MtgBlock::id, mtgPropertyKeys.BLOCK_ID)
    string(MtgBlock::name, mtgPropertyKeys.BLOCK_NAME) { autoValues(MtgBlock::name, "block_name") }

    uuid(MtgPrint::id, propertyKeys.PRINT_ID)
    uuid(MtgCard::id, propertyKeys.CARD_ID)
    uuid(MtgCardFace::id, propertyKeys.CARD_FACE_ID)
    uuid(MtgPrintFace::id, propertyKeys.PRINT_FACE_ID)

    exactString(MtgPrintIdentifier::scryfallId, mtgPropertyKeys.SCRYFALL_ID)

    exactString(MtgPrintIdentifier::scryfallOracleId, mtgPropertyKeys.SCRYFALL_ORACLE_ID)

    exactString(MtgPrintIdentifier::tcgplayerId, mtgPropertyKeys.TCGPLAYER_ID)

    exactString(MtgPrintIdentifier::cardKingdomId, mtgPropertyKeys.CARDKINGDOM_ID)

    exactString(MtgPrintIdentifier::cardmarketId, mtgPropertyKeys.CARDMARKET_ID)

    exactString(MtgPrintIdentifier::mtgArenaId, mtgPropertyKeys.MTGARENA_ID)

    exactString(MtgPrintIdentifier::mtgOnlineId, mtgPropertyKeys.MTGO_ID)

    exactString(MtgPrintIdentifier::mtgjsonId, mtgPropertyKeys.MTGJSON_ID)

    stringArray(CardImageColor::nearestColors, propertyKeys.ARTWORK_COLOR)
}

private val tableDependencies = mapOf(
    MtgCard::class to TableDependency(MtgPrint::class) { builder, ctx ->
        builder.innerJoin(MtgCard::class) { it.whereColumn(ctx.resolve(MtgCard::id), ctx.resolve(MtgPrint::cardId)) }
    },
    MtgCardFace::class to TableDependency(MtgCard::class) { builder, ctx ->
        builder.innerJoin(MtgCardFace::class) {
            it.whereColumn(
                ctx.resolve(MtgCardFace::cardId),
                ctx.resolve(MtgCard::id)
            )
        }
    },
    MtgCardFaceTranslation::class to TableDependency(MtgCardFace::class) { builder, ctx ->
        builder.innerJoin(MtgCardFaceTranslation::class) {
            it.whereColumn(ctx.resolve(MtgCardFaceTranslation::cardFaceId), ctx.resolve(MtgCardFace::id))
        }
    },
    MtgPrintFace::class to TableDependency(MtgCardFace::class) { builder, ctx ->
        builder.innerJoin(MtgPrintFace::class) {
            it
                .whereColumn(ctx.resolve(MtgPrintFace::cardFaceId), ctx.resolve(MtgCardFace::id))
                .whereColumn(ctx.resolve(MtgPrintFace::printId), ctx.resolve(MtgPrint::id))
        }
    },
    MtgPrintFaceTranslation::class to TableDependency(
        MtgPrintFace::class,
        MtgCardFaceTranslation::class
    ) { builder, ctx ->
        builder.leftJoin(MtgPrintFaceTranslation::class) {
            it
                .whereColumn(ctx.resolve(MtgPrintFaceTranslation::printFaceId), ctx.resolve(MtgPrintFace::id))
                .whereColumn(
                    ctx.resolve(MtgPrintFaceTranslation::language),
                    ctx.resolve(MtgCardFaceTranslation::language)
                )
        }
    },
    MtgPrintIdentifier::class to TableDependency(MtgPrint::class) { builder, ctx ->
        builder.leftJoin(MtgPrintIdentifier::class) {
            it.whereColumn(
                ctx.resolve(MtgPrintIdentifier::printId),
                ctx.resolve(MtgPrint::id)
            )
        }
    },
    MtgPrintPrice::class to TableDependency(MtgPrint::class) { builder, ctx ->
        builder.leftJoin(MtgPrintPrice::class) {
            it.whereColumn(
                ctx.resolve(MtgPrintPrice::printId),
                ctx.resolve(MtgPrint::id)
            )
        }
    },
    MtgSet::class to TableDependency(MtgPrint::class) { builder, ctx ->
        builder.innerJoin(MtgSet::class) { it.whereColumn(ctx.resolve(MtgSet::id), ctx.resolve(MtgPrint::setId)) }
    },
    MtgBlock::class to TableDependency(MtgSet::class) { builder, ctx ->
        builder.leftJoin(MtgBlock::class) { it.whereColumn(ctx.resolve(MtgBlock::id), ctx.resolve(MtgSet::blockId)) }
    },
    CardPrice::class to TableDependency(MtgPrint::class) { builder, ctx ->
        builder.leftJoin(CardPrice::class) {
            it
                .whereColumn(ctx.resolve(MtgPrint::id), ctx.resolve(CardPrice::cardId))
                .where(
                    ctx.resolve(CardPrice::game),
                    "=",
                    GameType.MAGIC_THE_GATHERING,
                    transformer = ctx.transformer(CardPrice::game),
                    placeholder = ctx.placeholder(CardPrice::game)
                )
        }
    },
    CardImage::class to TableDependency(MtgPrintFaceTranslation::class) { builder, ctx ->
        builder.leftJoin(CardImage::class) {
            it.whereColumn(
                ctx.resolve(CardImage::printTranslationId),
                ctx.resolve(MtgPrintFaceTranslation::id)
            )
        }
    },
    CardImageColor::class to TableDependency(MtgPrintFaceTranslation::class) { builder, ctx ->
        builder.leftJoin(CardImageColor::class) {
            it
                .where(
                    ctx.resolve(CardImageColor::game),
                    "=",
                    GameType.DISNEY_LORCANA,
                    transformer = ctx.transformer(CardImageColor::game),
                    placeholder = ctx.placeholder(CardImageColor::game)
                )
                .whereColumn(ctx.resolve(CardImageColor::printTranslationId), ctx.resolve(MtgPrintFaceTranslation::id))
        }
    }
)

val mtgBasicSearchQueryConfig = SearchQuerySqlConfig(
    baseTable = MtgPrint::class,
    tableDependencies = tableDependencies,
    customFields = mapOf(
        "printId" to CustomField(MtgPrint::id),
        "faceIndex" to CustomField(MtgCardFace::index),
        "language" to CustomField(MtgPrintFaceTranslation::language, MtgCardFaceTranslation::language)
    ),
    materializedView = MtgMaterializedView
)
