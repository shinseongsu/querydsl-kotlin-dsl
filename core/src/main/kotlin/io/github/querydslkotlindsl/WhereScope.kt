@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package io.github.querydslkotlindsl

import kotlin.internal.OnlyInputTypes
import kotlin.reflect.KProperty1

@DslMarker
annotation class QuerydslDslMarker

/**
 * Builds a [QuerySpec] for entity [T].
 *
 * ```
 * where<Book> {
 *     Book::title contains keyword        // keyword == null -> condition skipped
 *     Book::price.between(min, max)
 *     Book::author / Author::name eq "kim"
 *     or {
 *         Book::status eq ACTIVE
 *         Book::status eq PENDING
 *     }
 *     orderBy(Book::createdAt.desc())
 * }
 * ```
 *
 * Rules:
 * - Conditions written one per line are joined with AND.
 * - A null value skips that condition, so optional search filters need no `if`.
 * - `isIn` with an empty collection matches nothing (never "match everything").
 * - `isNull()` / `isNotNull()` are the way to compare against null.
 */
@QuerydslDslMarker
open class WhereScope<T> {
    private val conditions = mutableListOf<Condition>()
    private val orders = mutableListOf<SortOrder>()

    // ---- paths ----

    /** `Book::author / Author::name` : a path through a ManyToOne / OneToOne / Embedded property. */
    operator fun <M : Any, V> KProperty1<T, M?>.div(next: KProperty1<M, V>): PropertyPath<T, V> =
        PropertyPath(listOf(name, next.name))

    operator fun <M : Any, V> PropertyPath<T, M?>.div(next: KProperty1<M, V>): PropertyPath<T, V> =
        PropertyPath(names + next.name, alias)

    private fun KProperty1<T, *>.path(): PropertyPath<T, *> = PropertyPath<T, Any?>(listOf(name))

    // ---- equality ----

    infix fun <@OnlyInputTypes V> KProperty1<T, V>.eq(value: V?) = compare(path(), Operator.EQ, value)
    infix fun <@OnlyInputTypes V> PropertyPath<T, V>.eq(value: V?) = compare(this, Operator.EQ, value)
    infix fun <@OnlyInputTypes V> KProperty1<T, V>.ne(value: V?) = compare(path(), Operator.NE, value)
    infix fun <@OnlyInputTypes V> PropertyPath<T, V>.ne(value: V?) = compare(this, Operator.NE, value)

    // ---- comparison ----

    infix fun <@OnlyInputTypes V : Comparable<V>> KProperty1<T, V?>.gt(value: V?) = compare(path(), Operator.GT, value)
    infix fun <@OnlyInputTypes V : Comparable<V>> PropertyPath<T, V?>.gt(value: V?) = compare(this, Operator.GT, value)
    infix fun <@OnlyInputTypes V : Comparable<V>> KProperty1<T, V?>.ge(value: V?) = compare(path(), Operator.GE, value)
    infix fun <@OnlyInputTypes V : Comparable<V>> PropertyPath<T, V?>.ge(value: V?) = compare(this, Operator.GE, value)
    infix fun <@OnlyInputTypes V : Comparable<V>> KProperty1<T, V?>.lt(value: V?) = compare(path(), Operator.LT, value)
    infix fun <@OnlyInputTypes V : Comparable<V>> PropertyPath<T, V?>.lt(value: V?) = compare(this, Operator.LT, value)
    infix fun <@OnlyInputTypes V : Comparable<V>> KProperty1<T, V?>.le(value: V?) = compare(path(), Operator.LE, value)
    infix fun <@OnlyInputTypes V : Comparable<V>> PropertyPath<T, V?>.le(value: V?) = compare(this, Operator.LE, value)

    /** `from <= value <= to`. A null bound is left open; both null skips the condition. */
    fun <@OnlyInputTypes V : Comparable<V>> KProperty1<T, V?>.between(from: V?, to: V?) = addBetween(path(), from, to)
    fun <@OnlyInputTypes V : Comparable<V>> PropertyPath<T, V?>.between(from: V?, to: V?) = addBetween(this, from, to)

    // ---- strings ----

    /** Raw LIKE pattern; `%` and `_` in [pattern] act as wildcards. */
    infix fun KProperty1<T, String?>.like(pattern: String?) = addLike(path(), pattern, ignoreCase = false)
    infix fun PropertyPath<T, String?>.like(pattern: String?) = addLike(this, pattern, ignoreCase = false)

    infix fun KProperty1<T, String?>.contains(text: String?) = addLike(path(), text?.let { "%${escape(it)}%" }, false)
    infix fun PropertyPath<T, String?>.contains(text: String?) = addLike(this, text?.let { "%${escape(it)}%" }, false)
    infix fun KProperty1<T, String?>.containsIgnoreCase(text: String?) =
        addLike(path(), text?.let { "%${escape(it)}%" }, true)
    infix fun PropertyPath<T, String?>.containsIgnoreCase(text: String?) =
        addLike(this, text?.let { "%${escape(it)}%" }, true)

    infix fun KProperty1<T, String?>.startsWith(text: String?) = addLike(path(), text?.let { "${escape(it)}%" }, false)
    infix fun PropertyPath<T, String?>.startsWith(text: String?) = addLike(this, text?.let { "${escape(it)}%" }, false)
    infix fun KProperty1<T, String?>.endsWith(text: String?) = addLike(path(), text?.let { "%${escape(it)}" }, false)
    infix fun PropertyPath<T, String?>.endsWith(text: String?) = addLike(this, text?.let { "%${escape(it)}" }, false)

    // ---- collections ----

    infix fun <@OnlyInputTypes V> KProperty1<T, V>.isIn(values: Collection<V & Any>?) = addIn(path(), values, false)
    infix fun <@OnlyInputTypes V> PropertyPath<T, V>.isIn(values: Collection<V & Any>?) = addIn(this, values, false)
    infix fun <@OnlyInputTypes V> KProperty1<T, V>.notIn(values: Collection<V & Any>?) = addIn(path(), values, true)
    infix fun <@OnlyInputTypes V> PropertyPath<T, V>.notIn(values: Collection<V & Any>?) = addIn(this, values, true)

    // ---- null ----

    fun KProperty1<T, *>.isNull() = add(Condition.IsNull(path(), negated = false))
    fun PropertyPath<T, *>.isNull() = add(Condition.IsNull(this, negated = false))
    fun KProperty1<T, *>.isNotNull() = add(Condition.IsNull(path(), negated = true))
    fun PropertyPath<T, *>.isNotNull() = add(Condition.IsNull(this, negated = true))

    // ---- grouping ----

    /** Conditions inside are joined with OR. */
    fun or(block: WhereScope<T>.() -> Unit) = group(block) { Condition.Or(it) }

    /** Conditions inside are joined with AND. Useful inside [or]. */
    fun and(block: WhereScope<T>.() -> Unit) = group(block) { Condition.And(it) }

    /** Negates the AND of the conditions inside. */
    fun not(block: WhereScope<T>.() -> Unit) = group(block) { Condition.Not(Condition.And(it)) }

    // ---- sort ----

    fun KProperty1<T, *>.asc() = SortOrder(path(), Direction.ASC)
    fun KProperty1<T, *>.desc() = SortOrder(path(), Direction.DESC)
    fun PropertyPath<T, *>.asc() = SortOrder(this, Direction.ASC)
    fun PropertyPath<T, *>.desc() = SortOrder(this, Direction.DESC)

    fun orderBy(vararg orders: SortOrder) {
        this.orders += orders
    }

    // ---- internals ----

    private fun add(condition: Condition) {
        conditions += condition
    }

    private fun compare(path: PropertyPath<*, *>, operator: Operator, value: Any?) {
        if (value != null) add(Condition.Compare(path, operator, value))
    }

    private fun <V : Comparable<V>> addBetween(path: PropertyPath<*, *>, from: V?, to: V?) {
        compare(path, Operator.GE, from)
        compare(path, Operator.LE, to)
    }

    private fun addLike(path: PropertyPath<*, *>, pattern: String?, ignoreCase: Boolean) {
        if (pattern != null) add(Condition.Like(path, pattern, ignoreCase))
    }

    private fun addIn(path: PropertyPath<*, *>, values: Collection<Any>?, negated: Boolean) {
        when {
            values == null -> Unit
            values.isEmpty() -> if (!negated) add(Condition.AlwaysFalse) // `notIn(empty)` matches everything: skip
            else -> add(Condition.In(path, values.toList(), negated))
        }
    }

    private fun group(block: WhereScope<T>.() -> Unit, combine: (List<Condition>) -> Condition) {
        val inner = WhereScope<T>().apply(block)
        // Sort orders written inside a group still apply to the whole query.
        orders += inner.orders
        if (inner.conditions.isNotEmpty()) add(combine(inner.conditions.toList()))
    }

    /** The conditions and sort orders written so far. */
    fun build(): QuerySpec<T> = QuerySpec(
        condition = when (conditions.size) {
            0 -> null
            1 -> conditions.single()
            else -> Condition.And(conditions.toList())
        },
        orders = orders.toList(),
    )

    private fun escape(text: String): String = buildString(text.length) {
        for (c in text) {
            if (c == '%' || c == '_' || c == Condition.ESCAPE) append(Condition.ESCAPE)
            append(c)
        }
    }
}

/** Builds a [QuerySpec] for entity [T]. Store modules accept the block directly; use this to build one up front. */
inline fun <T> where(block: WhereScope<T>.() -> Unit): QuerySpec<T> = WhereScope<T>().apply(block).build()
