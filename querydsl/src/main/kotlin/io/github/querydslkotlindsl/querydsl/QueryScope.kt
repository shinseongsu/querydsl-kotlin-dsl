package io.github.querydslkotlindsl.querydsl

import io.github.querydslkotlindsl.PropertyPath
import io.github.querydslkotlindsl.Selection
import io.github.querydslkotlindsl.WhereScope
import kotlin.reflect.KProperty1

enum class JoinType { INNER, LEFT }

class JoinSpec @PublishedApi internal constructor(
    val path: PropertyPath<*, *>,
    val entityType: Class<*>,
    val joinType: JoinType,
    val fetch: Boolean,
)

/** An aggregate in the select list. Result types follow JPQL: count -> Long, sum of integers -> Long, avg -> Double. */
class Aggregate internal constructor(val function: Function, val path: PropertyPath<*, *>?) : Selection {
    enum class Function { COUNT, COUNT_DISTINCT, SUM, AVG, MIN, MAX }
}

/**
 * A whole QueryDSL query for root entity [T]: joins, select list, conditions (from [WhereScope]), group by, sort, paging.
 *
 * ```
 * queryFactory.selectFrom<Book> {
 *     leftJoin(Book::author, fetch = true)
 *     Book::price gt 10000
 *     Book::author / Author::name eq "kim"     // uses the LEFT JOIN above
 *     orderBy(Book::createdAt.desc())
 *     limit(20)
 * }.fetch()
 * ```
 */
class QueryScope<T : Any> @PublishedApi internal constructor() : WhereScope<T>() {
    @PublishedApi internal val joins = mutableListOf<JoinSpec>()
    internal val selections = mutableListOf<Selection>()
    internal val groupBys = mutableListOf<PropertyPath<*, *>>()
    internal var offset: Long? = null
    internal var limit: Long? = null

    // ---- joins (ManyToOne / OneToOne) ----

    inline fun <reified M : Any> join(property: KProperty1<T, M?>, fetch: Boolean = false) =
        addJoin(PropertyPath<T, M>(listOf(property.name)), M::class.java, JoinType.INNER, fetch)

    inline fun <reified M : Any> join(path: PropertyPath<T, M?>, fetch: Boolean = false) =
        addJoin(path, M::class.java, JoinType.INNER, fetch)

    inline fun <reified M : Any> leftJoin(property: KProperty1<T, M?>, fetch: Boolean = false) =
        addJoin(PropertyPath<T, M>(listOf(property.name)), M::class.java, JoinType.LEFT, fetch)

    inline fun <reified M : Any> leftJoin(path: PropertyPath<T, M?>, fetch: Boolean = false) =
        addJoin(path, M::class.java, JoinType.LEFT, fetch)

    @PublishedApi
    internal fun addJoin(path: PropertyPath<*, *>, type: Class<*>, joinType: JoinType, fetch: Boolean) {
        require(joins.none { it.path == path }) { "'$path' is already joined" }
        joins += JoinSpec(path, type, joinType, fetch)
    }

    // ---- select list (for select<T, R> { }) ----

    /**
     * Columns of the result. One column -> that value; several -> the constructor of R with that many parameters.
     * Use [col] for a direct property: `select(col(Book::title), Book::author / Author::name, count())`.
     */
    fun select(vararg selections: Selection) {
        this.selections += selections
    }

    fun <V> col(property: KProperty1<T, V>): PropertyPath<T, V> = PropertyPath(listOf(property.name))

    fun count() = Aggregate(Aggregate.Function.COUNT, null)
    fun count(property: KProperty1<T, *>) = Aggregate(Aggregate.Function.COUNT, col(property))
    fun count(path: PropertyPath<T, *>) = Aggregate(Aggregate.Function.COUNT, path)
    fun countDistinct(property: KProperty1<T, *>) = Aggregate(Aggregate.Function.COUNT_DISTINCT, col(property))
    fun countDistinct(path: PropertyPath<T, *>) = Aggregate(Aggregate.Function.COUNT_DISTINCT, path)
    fun sum(property: KProperty1<T, Number?>) = Aggregate(Aggregate.Function.SUM, col(property))
    fun sum(path: PropertyPath<T, Number?>) = Aggregate(Aggregate.Function.SUM, path)
    fun avg(property: KProperty1<T, Number?>) = Aggregate(Aggregate.Function.AVG, col(property))
    fun avg(path: PropertyPath<T, Number?>) = Aggregate(Aggregate.Function.AVG, path)
    fun min(property: KProperty1<T, Comparable<*>?>) = Aggregate(Aggregate.Function.MIN, col(property))
    fun min(path: PropertyPath<T, Comparable<*>?>) = Aggregate(Aggregate.Function.MIN, path)
    fun max(property: KProperty1<T, Comparable<*>?>) = Aggregate(Aggregate.Function.MAX, col(property))
    fun max(path: PropertyPath<T, Comparable<*>?>) = Aggregate(Aggregate.Function.MAX, path)

    // ---- group by, paging ----

    fun groupBy(vararg properties: KProperty1<T, *>) {
        groupBys += properties.map { col(it) }
    }

    fun groupBy(vararg paths: PropertyPath<T, *>) {
        groupBys += paths
    }

    fun offset(offset: Long) {
        this.offset = offset
    }

    fun limit(limit: Long) {
        this.limit = limit
    }
}
