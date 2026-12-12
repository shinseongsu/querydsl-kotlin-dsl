package io.github.querydslkotlindsl.jpa

import io.github.querydslkotlindsl.Condition
import io.github.querydslkotlindsl.Direction
import io.github.querydslkotlindsl.Operator
import io.github.querydslkotlindsl.PropertyPath
import io.github.querydslkotlindsl.QuerySpec
import jakarta.persistence.criteria.CriteriaBuilder
import jakarta.persistence.criteria.Expression
import jakarta.persistence.criteria.From
import jakarta.persistence.criteria.JoinType
import jakarta.persistence.criteria.Path
import jakarta.persistence.criteria.Predicate
import jakarta.persistence.criteria.Root
import jakarta.persistence.metamodel.Attribute
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification

/** Converts the condition into a Spring Data JPA [Specification]. No condition -> no WHERE clause. */
fun <T> QuerySpec<T>.toSpecification(): Specification<T> {
    val condition = condition
    return Specification { root, _, cb -> condition?.let { JpaPredicateBuilder(root, cb).build(it) } }
}

/** Converts the sort orders into a Spring Data [Sort]. Nested paths become `author.name`. */
fun QuerySpec<*>.toSort(): Sort = Sort.by(
    orders.map {
        Sort.Order(if (it.direction == Direction.ASC) Sort.Direction.ASC else Sort.Direction.DESC, it.path.toString())
    },
)

@Suppress("UNCHECKED_CAST")
internal class JpaPredicateBuilder<T>(private val root: Root<T>, private val cb: CriteriaBuilder) {
    // One LEFT JOIN per association prefix ("author", "author.publisher"), shared by every condition in the query.
    private val joins = mutableMapOf<String, From<*, *>>()

    fun build(condition: Condition): Predicate = when (condition) {
        is Condition.And -> cb.and(*condition.conditions.map(::build).toTypedArray())
        is Condition.Or -> cb.or(*condition.conditions.map(::build).toTypedArray())
        is Condition.Not -> cb.not(build(condition.condition))
        is Condition.Compare -> compare(condition)
        is Condition.Like -> {
            val path = resolve(condition.path) as Expression<String>
            if (condition.ignoreCase) {
                cb.like(cb.lower(path), condition.pattern.lowercase(), Condition.ESCAPE)
            } else {
                cb.like(path, condition.pattern, Condition.ESCAPE)
            }
        }
        is Condition.In -> resolve(condition.path).`in`(condition.values).let { if (condition.negated) cb.not(it) else it }
        is Condition.IsNull -> resolve(condition.path).let { if (condition.negated) cb.isNotNull(it) else cb.isNull(it) }
        Condition.AlwaysFalse -> cb.disjunction()
    }

    private fun compare(condition: Condition.Compare): Predicate {
        val path = resolve(condition.path)
        val value = condition.value
        return when (condition.operator) {
            Operator.EQ -> cb.equal(path, value)
            Operator.NE -> cb.notEqual(path, value)
            else -> {
                val left = path as Expression<Comparable<Any>>
                val right = value as Comparable<Any>
                when (condition.operator) {
                    Operator.GT -> cb.greaterThan(left, right)
                    Operator.GE -> cb.greaterThanOrEqualTo(left, right)
                    Operator.LT -> cb.lessThan(left, right)
                    Operator.LE -> cb.lessThanOrEqualTo(left, right)
                    else -> error("unreachable")
                }
            }
        }
    }

    /**
     * Associations on the way are LEFT JOINed so that `or { author.name eq x; title eq y }` still finds books
     * without an author (a plain `get` would be an implicit INNER JOIN and silently drop them).
     * Embedded values are navigated with `get`.
     */
    private fun resolve(path: PropertyPath<*, *>): Path<Any> {
        require(path.alias == null) { "'$path': joins by id are only supported by the querydsl module" }
        var current: Path<*> = root
        path.names.dropLast(1).forEachIndexed { index, name ->
            val from = current as? From<*, *>
            val next = current.get<Any>(name)
            current = if (from != null && (next.model as? Attribute<*, *>)?.isAssociation == true) {
                val key = path.names.take(index + 1).joinToString(".")
                joins.getOrPut(key) { from.join<Any, Any>(name, JoinType.LEFT) }
            } else {
                next
            }
        }
        return current.get(path.names.last())
    }
}
