package dev.cowzy.cardgourmet.elrond.config

import dev.cowzy.cardgourmet.chef.commons.model.GameType
import dev.cowzy.cardgourmet.commons.i18n.UserLanguage
import dev.cowzy.cardgourmet.commons.toSimpleString
import dev.cowzy.cardgourmet.elrond.*
import dev.cowzy.cardgourmet.elrond.database.ElrondFilter
import dev.cowzy.cardgourmet.elrond.property.SearchQueryProperty
import dev.cowzy.cardgourmet.elrond.query.*
import dev.cowzy.cardgourmet.elrond.values.ProvidedValue
import dev.cowzy.kuery.query.SelectQueryBuilder
import dev.cowzy.kuery.query.selectBuilder
import kotlinx.serialization.Serializable
import java.sql.Connection
import java.util.*
import kotlin.reflect.KClass
import kotlin.reflect.KProperty1

open class SearchQueryExecutor<SearchFlag : Enum<SearchFlag>, DistinctMode : Enum<DistinctMode>>(
    val config: SearchQuerySqlConfig,
    val gameType: GameType,
    val flags: Set<SearchFlag>,
    val sortModes: List<SortMode>,
    val distinctModes: Map<DistinctMode, KProperty1<*, UUID>>,
    val fallbackDistinctMode: DistinctMode,
    val fallbackSortMode: (QueryExpression) -> SortMode,
    val properties: List<dev.cowzy.cardgourmet.elrond.property.SearchQueryProperty<out Any>>,
    val attemptTransformers: List<SearchQueryTransformer<SearchFlag, DistinctMode>>,
    val customTables: ((SearchQuery<SearchFlag, DistinctMode>, SearchQueryMode) -> Set<KClass<*>>)?,
    val customBuilder: ((SearchQuery<SearchFlag, DistinctMode>, SearchQueryMode, SelectQueryBuilder, ExecutionContext) -> Unit)?
) {
    // Replaced as a whole by refreshQueryFilters while searches run, volatile so other threads see the new lists.
    @Volatile
    lateinit var filters: List<QueryFilter>
    @Volatile
    var fallbackFilter: QueryFilter? = null

    /** Outcome of [refreshQueryFilters]: skipped filters by primary keyword, with the reason. */
    data class FilterRefreshResult(val loaded: Int, val skipped: Map<String, String>)

    @Serializable
    data class SearchQueryFilter(
        val keywords: List<String>,
        val properties: List<SearchQueryProperty>,
        val providesValues: Boolean,
        val strictValues: Boolean,
        val inverted: Boolean,
        val isDynamic: Boolean
    )

    @Serializable
    data class SearchQueryProperty(
        val key: String,
        val valueTypes: List<ValueType>,
        val operators: List<String>,
        val providedValueTypes: List<String>,
    )

    /** A property as registered in code, independent of the filters that use it. */
    @Serializable
    data class PropertyDescription(
        val key: String,
        /** Implementation class, e.g. NumericColumnProperty. */
        val type: String,
        /** Translation key of the property descriptor. */
        val descriptorKey: String,
        val valueTypes: List<ValueType>,
        val operators: List<String>,
        val providesValues: Boolean,
        val strictValues: Boolean,
        val isDynamic: Boolean,
    )

    @Serializable
    data class ValueType(
        val type: String,
        val format: String?
    )

    @Serializable
    data class FilterValues(
        val total: Int,
        val matches: Int,
        val values: List<FilterValue>,
        val isDynamic: Boolean
    )

    @Serializable
    data class FilterValue(
        val value: String,
        val displayValue: String,
        val type: String,
        val aliases: List<String>?,
        val resolvesTo: String?,
        val resolvesToOperator: SearchQueryOperator?,
        val languages: Set<String>,
    )

    init {
        val duplicateProperties = this.properties.groupBy { it.key }.filter { it.value.size > 1 }
        if (duplicateProperties.isNotEmpty()) {
            throw IllegalArgumentException("Duplicate properties found: ${duplicateProperties.keys}")
        }
    }

    /**
     * Loads the filters of this game from the database and replaces the current ones. Filters this executor can not
     * serve are skipped instead of failing the whole refresh, so one bad row never takes down the search.
     */
    fun refreshQueryFilters(connection: Connection): FilterRefreshResult {
        val databaseFilters = ElrondFilter::class.selectBuilder()
            .where(ElrondFilter::game, this.gameType)
            .getTyped<ElrondFilter>(connection)

        // Filters are stored per game, but executors of the same game register different property sets
        // (e.g. collection search adds user card properties). Skip filters this executor cannot serve.
        val propertiesByKey = this.properties.associateBy { it.key }
        val skipped = mutableMapOf<String, String>()
        val filters = databaseFilters.mapNotNull { filter ->
            val unknownProperties = filter.properties.filter { it !in propertiesByKey }
            if (unknownProperties.isNotEmpty()) {
                skipped[filter.primaryKeyword] = "Unknown properties: ${unknownProperties.joinToString()}"
                return@mapNotNull null
            }

            val properties = filter.properties.map { propertiesByKey.getValue(it) }
            try {
                validateFilterProperties(filter.primaryKeyword, properties)
            } catch (e: IllegalArgumentException) {
                skipped[filter.primaryKeyword] = e.message ?: "Invalid filter"
                return@mapNotNull null
            }

            QueryFilter(
                key = filter.primaryKeyword,
                keywords = listOf(filter.primaryKeyword, *filter.secondaryKeywords.toTypedArray()),
                properties = properties,
                ignoreReferenceKeywords = filter.ignoreReferenceKeywords.toSet(),
                inverted = filter.isInverted,
                isFallbackFilter = filter.isFallbackFilter
            )
        }

        this.fallbackFilter = filters.singleOrNull { it.isFallbackFilter }
        this.filters = filters.sortedBy { it.key }

        return FilterRefreshResult(filters.size, skipped)
    }

    suspend fun describeSearchFilters(attributes: ContextAttributes, query: String?): List<SearchQueryFilter> {
        val filters = this.filters.filter { filter ->
            query?.let { query ->
                filter.keywords.any { it.toSimpleString().contains(query.toSimpleString()) }
            } ?: true
        }

        return filters.map { filter ->
            var allowsAnyValue = false
            var providesValues = false

            val properties = filter.properties.map { property ->
                val valueTypes = describeValueTypes(property)

                val operators = property.supportedOperators.map { it.value }

                val provider = property.valueDefinition.provider
                if (provider != null) {
                    allowsAnyValue = allowsAnyValue || !provider.strictValues
                    providesValues = true
                    valueTypes.add(ValueType("string", null))
                } else {
                    allowsAnyValue = true
                }

                val providedValueTypes = provider?.getValues(attributes)?.map { it.type }?.distinct() ?: emptyList()

                SearchQueryProperty(property.key, valueTypes.sortedBy { it.type }, operators, providedValueTypes)
            }

            SearchQueryFilter(
                filter.keywords,
                properties,
                providesValues,
                !allowsAnyValue,
                filter.inverted,
                filter.properties.any { it.isDynamic }
            )
        }.sortedBy { it.keywords.first() }
    }

    fun describeProperties(): List<PropertyDescription> = properties.map { property ->
        val provider = property.valueDefinition.provider
        val valueTypes = describeValueTypes(property)
        if (provider != null) valueTypes.add(ValueType("string", null))

        PropertyDescription(
            key = property.key,
            type = property::class.simpleName ?: "unknown",
            descriptorKey = property.descriptor.propertyKey,
            valueTypes = valueTypes.sortedBy { it.type },
            operators = property.supportedOperators.map { it.value },
            providesValues = provider != null,
            strictValues = provider?.strictValues == true,
            isDynamic = property.isDynamic,
        )
    }.sortedBy { it.key }

    private fun describeValueTypes(property: dev.cowzy.cardgourmet.elrond.property.SearchQueryProperty<out Any>): MutableSet<ValueType> {
        val valueDefinitions = property.valueDefinition.supportedValueTypes.associateWith { property.valueDefinition.getDefinition(it) }

        return valueDefinitions.mapNotNull { (type, definition) ->
            val valueType = when (type) {
                StringValue::class -> "string"
                NumberValue::class -> "number"
                RegexValue::class -> "regex"
                else -> return@mapNotNull null
            }

            ValueType(valueType, definition.format)
        }.toMutableSet()
    }

    suspend fun getFilterValueTypes(attributes: ContextAttributes): List<String> {
        return filters.flatMap { filter ->
            filter.properties.flatMap { property ->
                property.valueDefinition.provider?.getValues(attributes)?.map { it.type } ?: emptyList()
            }
        }.distinct().sorted()
    }

    suspend fun getFilterValues(
        attributes: ContextAttributes,
        keyword: String,
        amount: Int,
        query: String?,
        preferredLanguage: String? = null,
        type: String? = null,
        operator: SearchQueryOperator? = null,
        locale: UserLanguage? = null,
    ): FilterValues? {
        val filter = this.filters.firstOrNull { it.keywords.contains(keyword.lowercase()) } ?: return null

        val providers = filter.properties
            .filter { operator == null || it.supportedOperators.contains(operator) }
            .mapNotNull { it.valueDefinition.provider }

        val providedValues = mutableListOf<ProvidedValue<*>>()
        val totalCount: Int
        val matchCount: Int

        if (query != null) {
            val usedInputs = mutableSetOf<String>()

            // First, find any exact matches
            val exactMatches = providers
                .mapNotNull { it.findValue(attributes, query) }
                .filter { type == null || it.type == type }
                .filter { usedInputs.add(it.input.lowercase()) }
                .sortedBy { it.input }

            // Next, find any values that contain the keyword.
            var fuzzyMatches = providers.flatMap { it.getValues(attributes, query, preferredLanguage) }
                .filter { type == null || it.type == type }
                .filter { usedInputs.add(it.input.lowercase()) }
                .sortedBy { it.input }

            // If there are no fuzzy matches, search again without the language
            if (fuzzyMatches.isEmpty() && preferredLanguage != null) {
                fuzzyMatches = providers.flatMap { it.getValues(attributes, query, null) }
                    .filter { type == null || it.type == type }
                    .filter { usedInputs.add(it.input.lowercase()) }
                    .sortedBy { it.input }
            }

            val matches = exactMatches + fuzzyMatches
            providedValues.addAll(matches.take(amount))

            matchCount = matches.size
            totalCount = providers.sumOf { it.getValues(attributes).count() }
        } else {
            var values = providers.flatMap { it.getValues(attributes, preferredLanguage) }
                .filter { type == null || it.type == type }
                .sortedBy { it.input }

            // If there are no values, search again without the language
            if (values.isEmpty() && preferredLanguage != null) {
                values = providers.flatMap { it.getValues(attributes, null) }
                    .filter { type == null || it.type == type }
                    .sortedBy { it.input }
            }

            providedValues.addAll(values.take(amount))

            matchCount = values.size
            totalCount = providers.flatMap { it.getValues(attributes) }.size
        }

        return FilterValues(
            total = totalCount,
            matches = matchCount,
            values = providedValues.map { value ->
                FilterValue(
                    value = value.input,
                    displayValue = locale?.let { value.resolvesTo.translatedDisplay(it) } ?: value.input,
                    type = value.type,
                    aliases = value.aliases.sorted().takeIf { it.isNotEmpty() },
                    resolvesTo = value.resolvesTo.display.takeIf { !value.resolvesTo.display.equals(value.input, ignoreCase = true) },
                    resolvesToOperator = value.resolvesTo.operator,
                    languages = value.languages,
                )
            },
            isDynamic = filter.properties.any { it.isDynamic },
        )
    }
}

typealias SearchQueryTransformer<F, D> = (SearchQuery<F, D>) -> SearchQuery<F, D>?

class SearchQueryExecutorBuilder<SearchFlag : Enum<SearchFlag>, DistinctMode : Enum<DistinctMode>>(
    private val config: SearchQuerySqlConfig,
    private val gameType: GameType
) {

    private val flags = mutableSetOf<SearchFlag>()
    private val sortModes = mutableListOf<SortMode>()
    private var fallbackSortMode: (QueryExpression) -> SortMode = { sortModes.first() }
    private var fallbackDistinctMode: DistinctMode? = null
    private val distinctModes = mutableMapOf<DistinctMode, KProperty1<*, UUID>>()
    private val properties = mutableListOf<SearchQueryProperty<out Any>>()
    private val attemptTransformers = mutableListOf<SearchQueryTransformer<SearchFlag, DistinctMode>>()
    private var customTables: ((SearchQuery<SearchFlag, DistinctMode>, SearchQueryMode) -> Set<KClass<*>>)? = null
    private var customBuilder: ((SearchQuery<SearchFlag, DistinctMode>, SearchQueryMode, SelectQueryBuilder, ExecutionContext) -> Unit)? = null

    fun flags(vararg flags: SearchFlag) = this.apply { this.flags.addAll(flags) }

    fun sortModes(vararg sortModes: SortMode, fallback: (QueryExpression) -> SortMode) = this.apply {
        this.sortModes.addAll(sortModes)
        this.fallbackSortMode = fallback
    }

    fun properties(properties: List<SearchQueryProperty<out Any>>) = this.apply { this.properties.addAll(properties) }

    fun transformAttempt(transform: SearchQueryTransformer<SearchFlag, DistinctMode>) = this.apply { this.attemptTransformers.add(transform) }

    fun customTables(builder: (SearchQuery<SearchFlag, DistinctMode>, SearchQueryMode) -> Set<KClass<*>>) = this.apply { this.customTables = builder }

    fun customBuilder(builder: (SearchQuery<SearchFlag, DistinctMode>, SearchQueryMode, SelectQueryBuilder, ExecutionContext) -> Unit) = this.apply { this.customBuilder = builder }

    fun fallbackDistinctMode(distinctMode: DistinctMode) = this.apply { this.fallbackDistinctMode = distinctMode }

    fun distinctMode(distinctMode: DistinctMode, property: KProperty1<*, UUID>) = this.apply {
        if (fallbackDistinctMode == null) fallbackDistinctMode = distinctMode
        this.distinctModes[distinctMode] = property
    }

    fun build() = SearchQueryExecutor(
        config = config,
        gameType = gameType,
        flags = flags,
        sortModes = sortModes,
        fallbackSortMode = fallbackSortMode,
        properties = properties,
        attemptTransformers = attemptTransformers,
        customTables = customTables,
        customBuilder = customBuilder,
        distinctModes = distinctModes,
        fallbackDistinctMode = distinctModes.keys.first()
    )
}
