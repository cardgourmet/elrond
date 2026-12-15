package dev.cowzy.cardgourmet.elrond.property

import dev.cowzy.cardgourmet.commons.toSimpleString
import dev.cowzy.cardgourmet.elrond.*
import dev.cowzy.cardgourmet.elrond.descriptor.PropertyDescriptor
import dev.cowzy.kuery.query.SelectQueryBuilder
import dev.cowzy.kuery.reflection.table
import kotlin.reflect.KProperty1

open class StringColumnProperty(
    protected val column: KProperty1<*, *>,
    private val simpleColumn: KProperty1<*, *>? = null,
    mapContainsToEquals: Boolean = false,
    descriptor: PropertyDescriptor,
    key: String? = null
) : StringSearchQueryProperty(
    simplify = simpleColumn != null,
    affectedTables = arrayOf(column.table()),
    descriptor = descriptor,
    mapContainsToEquals = mapContainsToEquals,
    key = key
) {

    override val valueDefinition = QueryValueDefinition<QueryValue<*>> {
        StringValue::class {
            transform {
                return@transform when {
                    simpleColumn == null || it.exact -> it
                    else -> StringValue(it.value.toSimpleString())
                }
            }
        }

        RegexValue::class {
            transform { it }
        }
    }

    override fun applyProperty(builder: SelectQueryBuilder, ctx: ExecutionContext) = Unit

    override fun getRawSql(value: QueryValue<*>, ctx: ExecutionContext) = when {
        simpleColumn != null && value is StringValue && !value.exact -> ctx.resolve(simpleColumn)
        else -> ctx.resolve(column)
    }

}