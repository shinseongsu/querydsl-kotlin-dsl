package io.github.querydslkotlindsl

/**
 * A path of property names from the root entity, e.g. `author.name`.
 * [T] is the root entity type and [V] the type of the value the path points at.
 */
class PropertyPath<T, out V>(val names: List<String>) : Selection {
    init {
        require(names.isNotEmpty()) { "empty property path" }
    }

    override fun equals(other: Any?) = other is PropertyPath<*, *> && other.names == names
    override fun hashCode() = names.hashCode()
    override fun toString() = names.joinToString(".")
}

/** Something that can appear in a select list: a [PropertyPath] or an aggregate defined by a store module. */
interface Selection

/**
 * Store-independent condition tree. Each store module (jpa, querydsl, ...) converts it into its own query type.
 */
sealed interface Condition {
    data class And(val conditions: List<Condition>) : Condition
    data class Or(val conditions: List<Condition>) : Condition
    data class Not(val condition: Condition) : Condition
    data class Compare(val path: PropertyPath<*, *>, val operator: Operator, val value: Any) : Condition

    /** [pattern] is the final LIKE pattern. Wildcards in user input have already been escaped with [ESCAPE]. */
    data class Like(val path: PropertyPath<*, *>, val pattern: String, val ignoreCase: Boolean) : Condition
    data class In(val path: PropertyPath<*, *>, val values: Collection<Any>, val negated: Boolean) : Condition
    data class IsNull(val path: PropertyPath<*, *>, val negated: Boolean) : Condition

    /** Matches nothing. Produced by `isIn(emptyList())` so an empty filter never turns into "match everything". */
    data object AlwaysFalse : Condition

    companion object {
        const val ESCAPE: Char = '\\'
    }
}

enum class Operator { EQ, NE, GT, GE, LT, LE }

enum class Direction { ASC, DESC }

data class SortOrder(val path: PropertyPath<*, *>, val direction: Direction)

/** The result of a `where { }` block: an optional condition (null = no filter) and the sort orders. */
class QuerySpec<T> internal constructor(
    val condition: Condition?,
    val orders: List<SortOrder>,
)
