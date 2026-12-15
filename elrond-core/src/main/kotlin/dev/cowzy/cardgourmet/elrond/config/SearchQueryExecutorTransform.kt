package dev.cowzy.cardgourmet.elrond.config

data class SearchQueryExecutorTransform(
    val applyProperties: (QueryFilterBuilder.() -> Unit)?,
    val transformConfig: ((SearchQuerySqlConfig) -> SearchQuerySqlConfig)?
)