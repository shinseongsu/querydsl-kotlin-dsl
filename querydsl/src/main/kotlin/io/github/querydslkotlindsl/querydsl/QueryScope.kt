@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package io.github.querydslkotlindsl.querydsl

import kotlin.internal.OnlyInputTypes
import io.github.querydslkotlindsl.PropertyPath
import io.github.querydslkotlindsl.Selection
import io.github.querydslkotlindsl.WhereScope
import kotlin.reflect.KProperty1

enum class JoinType { INNER, LEFT }

/** A join in declaration order. [alias] is the JPQL variable the joined entity gets. */
sealed class JoinSpec(val alias: String, val entityType: Class<*>, val joinType: JoinType)

/** Join through a mapped association: `join(Book::author)`. */
class AssociationJoin internal constructor(
    val path: PropertyPath<*, *>,
    alias: String,
    entityType: Class<*>,
    joinType: JoinType,
    val fetch: Boolean,
) : JoinSpec(alias, entityType, joinType)

/** Join of another entity by id, without an association: `join(Author::id, on = Book::authorId)`. */
class EntityJoin internal constructor(
    alias: String,
    entityType: Class<*>,
    joinType: JoinType,
    val target: PropertyPath<*, *>,
    val source: PropertyPath<*, *>,
) : JoinSpec(alias, entityType, joinType)

/**
 * An entity joined by id. Call it with one of that entity's properties to use the property in the query:
 * `author(Author::name) eq "Kim"`, `select(author(Author::name))`, `groupBy(author(Author::name))`.
 */
class EntityRef<T, A> @PublishedApi internal constructor(val alias: String) {
    operator fun <V> invoke(property: KProperty1<A, V>): PropertyPath<T, V> = PropertyPath(listOf(property.name), alias)
}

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
class QueryScope<T : Any> @PublishedApi internal constructor(rootType: Class<T>) : WhereScope<T>() {
    internal val rootAlias = JpqlNames.variable(rootType.simpleName)
    internal val joins = mutableListOf<JoinSpec>()
    internal val selections = mutableListOf<Selection>()
    internal val groupBys = mutableListOf<PropertyPath<*, *>>()
    internal var offset: Long? = null
    internal var limit: Long? = null

    // ---- joins through an association (ManyToOne / OneToOne) ----

    inline fun <reified M : Any> join(property: KProperty1<T, M?>, fetch: Boolean = false) =
        addAssociationJoin(PropertyPath<T, M>(listOf(property.name)), M::class.java, JoinType.INNER, fetch)

    inline fun <reified M : Any> join(path: PropertyPath<T, M?>, fetch: Boolean = false) =
        addAssociationJoin(path, M::class.java, JoinType.INNER, fetch)

    inline fun <reified M : Any> leftJoin(property: KProperty1<T, M?>, fetch: Boolean = false) =
        addAssociationJoin(PropertyPath<T, M>(listOf(property.name)), M::class.java, JoinType.LEFT, fetch)

    inline fun <reified M : Any> leftJoin(path: PropertyPath<T, M?>, fetch: Boolean = false) =
        addAssociationJoin(path, M::class.java, JoinType.LEFT, fetch)

    // ---- joins of another entity by id (no association, e.g. aggregates that reference each other by id) ----

    /**
     * `val author = join(Author::id, on = Book::authorId)` -> `inner join Author author on author.id = book.authorId`.
     * The two properties must have the same type.
     */
    inline fun <reified A : Any, @OnlyInputTypes K> join(target: KProperty1<A, K>, on: KProperty1<T, K>): EntityRef<T, A> =
        addEntityJoin(A::class.java, target.name, PropertyPath<T, K>(listOf(on.name)), JoinType.INNER)

    /** Like [join], with the source taken from another joined entity: `join(Publisher::id, on = author(Author::publisherId))`. */
    inline fun <reified A : Any, @OnlyInputTypes K> join(target: KProperty1<A, K>, on: PropertyPath<T, K>): EntityRef<T, A> =
        addEntityJoin(A::class.java, target.name, on, JoinType.INNER)

    /** LEFT JOIN version of [join]: rows of the root entity without a match are kept, with nulls for [A]. */
    inline fun <reified A : Any, @OnlyInputTypes K> leftJoin(target: KProperty1<A, K>, on: KProperty1<T, K>): EntityRef<T, A> =
        addEntityJoin(A::class.java, target.name, PropertyPath<T, K>(listOf(on.name)), JoinType.LEFT)

    inline fun <reified A : Any, @OnlyInputTypes K> leftJoin(target: KProperty1<A, K>, on: PropertyPath<T, K>): EntityRef<T, A> =
        addEntityJoin(A::class.java, target.name, on, JoinType.LEFT)

    @PublishedApi
    internal fun addAssociationJoin(path: PropertyPath<*, *>, type: Class<*>, joinType: JoinType, fetch: Boolean) {
        require(joins.none { it is AssociationJoin && it.path == path }) { "'$path' is already joined" }
        joins += AssociationJoin(path, newAlias((listOfNotNull(path.alias) + path.names).joinToString("_")), type, joinType, fetch)
    }

    @PublishedApi
    internal fun <A> addEntityJoin(type: Class<A>, targetProperty: String, source: PropertyPath<*, *>, joinType: JoinType): EntityRef<T, A> {
        val alias = newAlias(type.simpleName)
        joins += EntityJoin(alias, type, joinType, PropertyPath<T, Any?>(listOf(targetProperty), alias), source)
        return EntityRef(alias)
    }

    private fun newAlias(name: String): String {
        val base = JpqlNames.variable(name)
        val taken = joins.map { it.alias }.toSet() + rootAlias
        return generateSequence(1) { it + 1 }.map { if (it == 1) base else "$base$it" }.first { it !in taken }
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
