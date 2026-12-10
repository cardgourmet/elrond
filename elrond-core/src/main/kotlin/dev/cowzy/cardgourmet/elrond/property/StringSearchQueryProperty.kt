package dev.cowzy.cardgourmet.elrond.property

import dev.cowzy.cardgourmet.commons.toSimpleString
import dev.cowzy.cardgourmet.elrond.*
import dev.cowzy.cardgourmet.elrond.descriptor.PropertyDescriptor
import dev.cowzy.kuery.query.WhereQueryBuilder
import dev.cowzy.kuery.query.whereNotNull
import kotlin.reflect.KClass

abstract class StringSearchQueryProperty(
    affectedTables: Array<KClass<*>>,
    private val simplify: Boolean = false,
    private val mapContainsToEquals: Boolean = false,
    descriptor: PropertyDescriptor,
    key: String? = null
) : SearchQueryProperty<QueryValue<*>>(
    supportedOperators = stringQueryOperators,
    affectedTables = affectedTables,
    descriptor = descriptor,
    key = key
) {

    override val valueDefinition = QueryValueDefinition<QueryValue<*>> {
        StringValue::class {
            transform {
                when {
                    simplify && !it.exact -> StringValue(it.value.toSimpleString())
                    else -> it
                }
            }
        }

        RegexValue::class {
            transform { it }
        }
    }

    override suspend fun <T : WhereQueryBuilder<T>> applyCondition(
        builder: T,
        operator: SearchQueryOperator,
        value: QueryValue<*>,
        ctx: ExecutionContext
    ) {
        val mappedOperator = when {
            mapContainsToEquals && operator == SearchQueryOperator.CONTAINS -> SearchQueryOperator.EQUALS
            else -> operator
        }

        val rawSql = getRawSql(value, ctx)
        builder.whereNotNull(rawSql)

        when (value) {
            is StringValue -> when (mappedOperator) {
//                SearchQueryOperator.EQUALS -> builder.where("UPPER($rawSql)", "=", value = value.value.uppercase())
                SearchQueryOperator.EQUALS -> builder.where(rawSql, "ILIKE", value = value.value)
                SearchQueryOperator.CONTAINS -> builder.where(rawSql, "ILIKE", value = "%${value.value}%")
                else -> throw IllegalStateException("Unsupported operator: $mappedOperator")
            }

            is RegexValue -> {
                val pattern = when (operator) {
                    SearchQueryOperator.EQUALS -> value.value.pattern.toFullMatchRegex().toPostgresRegex()
                    SearchQueryOperator.CONTAINS -> value.value.pattern.toPostgresRegex()
                    else -> throw IllegalStateException("Unsupported operator: $operator")
                }

                builder.where(rawSql, "~*", value = pattern)
            }

            else -> throw IllegalStateException("Unsupported value type: ${value::class.simpleName}")
        }
    }

    abstract fun getRawSql(value: QueryValue<*>, ctx: ExecutionContext): String

}
