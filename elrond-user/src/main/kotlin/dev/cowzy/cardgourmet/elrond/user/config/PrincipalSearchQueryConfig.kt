package dev.cowzy.cardgourmet.elrond.user.config

import dev.cowzy.cardgourmet.chef.commons.model.*
import dev.cowzy.cardgourmet.commons.user.*
import dev.cowzy.cardgourmet.elrond.config.*
import dev.cowzy.cardgourmet.elrond.user.property.list.*
import dev.cowzy.kuery.query.*
import dev.cowzy.kuery.reflection.*
import kotlin.reflect.*

fun QueryFilterBuilder.configurePrincipalSearchQueryProperties(
    printIdColumn: KProperty1<*, *>,
    printCardIdColumn: KProperty1<*, *>,
    findListBySlugAndUsername: suspend (User?, String, String?) -> ListDetails?,
    getUserLists: suspend (User) -> List<ListDetails>
) {
    val listSlugValueProvider = UserListValueProvider(findListBySlugAndUsername, getUserLists)
    val listSlugProperty = ListSlugProperty(printIdColumn, printCardIdColumn).apply { this.isDynamic = true }
    val listIdProperty = ListIdProperty(printIdColumn, printCardIdColumn).apply { this.isDynamic = true }

    property(listSlugProperty, listSlugValueProvider)
    property(listIdProperty)
}

fun SearchQuerySqlConfig.withPrincipalContext(game: GameType, printIdColumn: KProperty1<*, *>): SearchQuerySqlConfig {
    return this.copy(
        tableDependencies = this.tableDependencies + mapOf(
            UserListResource::class to TableDependency(printIdColumn.table()) { builder, ctx ->
                builder.leftJoin(UserListResource::class) {
                    it.where(UserListResource::game, game)
                    it.where(UserListResource::resourceType, ListResourceType.CARD)
                    it.whereColumn(UserListResource::resourceId, ctx.resolve(printIdColumn))
                }
            },
            UserList::class to TableDependency(UserListResource::class) { builder, ctx ->
                builder.leftJoin(UserList::class) {
                    it.whereColumn(UserListResource::listId, UserList::id)
                }
            },
            User::class to TableDependency(UserList::class) { builder, ctx ->
                builder.leftJoin(User::class) {
                    it.whereColumn(UserList::userId, User::id)
                }
            },
        )
    )
}
