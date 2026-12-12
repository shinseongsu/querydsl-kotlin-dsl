package io.github.querydslkotlindsl.querydsl

import com.querydsl.core.BooleanBuilder
import com.querydsl.core.types.ConstantImpl
import com.querydsl.core.types.EntityPath
import com.querydsl.core.types.Expression
import com.querydsl.core.types.ExpressionUtils
import com.querydsl.core.types.Ops
import com.querydsl.core.types.Order
import com.querydsl.core.types.OrderSpecifier
import com.querydsl.core.types.Predicate
import com.querydsl.core.types.dsl.Expressions
import com.querydsl.core.types.dsl.PathBuilder
import io.github.querydslkotlindsl.Condition
import io.github.querydslkotlindsl.Direction
import io.github.querydslkotlindsl.Operator
import io.github.querydslkotlindsl.PropertyPath
import io.github.querydslkotlindsl.QuerySpec
import org.springframework.data.domain.Sort

/**
 * Converts the condition into a QueryDSL [Predicate] on [root] (e.g. `QBook.book`).
 * Returns null when the block has no condition; QueryDSL's `where(...)` ignores null.
 */
fun <T> QuerySpec<T>.toPredicateOrNull(root: EntityPath<T>): Predicate? =
    condition?.let { QuerydslPredicateBuilder(root).build(it) }

/** Like [toPredicateOrNull] but never null (an empty [BooleanBuilder] adds no WHERE clause). */
fun <T> QuerySpec<T>.toPredicate(root: EntityPath<T>): Predicate = toPredicateOrNull(root) ?: BooleanBuilder()

fun <T> QuerySpec<T>.toOrderSpecifiers(root: EntityPath<T>): Array<OrderSpecifier<*>> {
    val builder = QuerydslPredicateBuilder(root)
    return orders.map {
        @Suppress("UNCHECKED_CAST")
        OrderSpecifier(
            if (it.direction == Direction.ASC) Order.ASC else Order.DESC,
            builder.path(it.path) as Expression<Comparable<Any>>,
        )
    }.toTypedArray()
}

@PublishedApi
internal fun QuerySpec<*>.toSort(): Sort = Sort.by(
    orders.map {
        Sort.Order(if (it.direction == Direction.ASC) Sort.Direction.ASC else Sort.Direction.DESC, it.path.toString())
    },
)

/**
 * @param associationAliases aliases of association joins by path (`author` -> its alias). A path that starts with a
 * joined prefix is resolved from that alias, so `Book::author / Author::name` after `leftJoin(Book::author)` uses the
 * LEFT JOIN.
 * @param entityAliases entities joined by id, by alias. Paths with [PropertyPath.alias] start there.
 */
internal class QuerydslPredicateBuilder(
    root: EntityPath<*>,
    private val associationAliases: Map<PropertyPath<*, *>, PathBuilder<*>> = emptyMap(),
    private val entityAliases: Map<String, PathBuilder<*>> = emptyMap(),
) {
    // Same type and variable name as the Q class, so the predicate can be mixed with hand-written QueryDSL.
    private val rootPath: PathBuilder<*> = root as? PathBuilder<*> ?: PathBuilder(root.type, root.metadata)

    @Suppress("UNCHECKED_CAST")
    fun path(path: PropertyPath<*, *>): PathBuilder<Any> {
        val start = path.alias?.let { entityAliases[it] ?: error("'$path' refers to an entity that is not joined") } ?: rootPath
        for (size in path.names.size downTo 1) {
            val alias = associationAliases[PropertyPath<Any, Any?>(path.names.take(size), path.alias)] ?: continue
            return path.names.drop(size).fold(alias) { acc, name -> acc.get(name) } as PathBuilder<Any>
        }
        return path.names.fold(start) { acc, name -> acc.get(name) } as PathBuilder<Any>
    }

    fun build(condition: Condition): Predicate = when (condition) {
        is Condition.And -> ExpressionUtils.allOf(condition.conditions.map(::build))!!
        is Condition.Or -> ExpressionUtils.anyOf(condition.conditions.map(::build))!!
        is Condition.Not -> build(condition.condition).not()
        is Condition.Compare -> Expressions.booleanOperation(
            when (condition.operator) {
                Operator.EQ -> Ops.EQ
                Operator.NE -> Ops.NE
                Operator.GT -> Ops.GT
                Operator.GE -> Ops.GOE
                Operator.LT -> Ops.LT
                Operator.LE -> Ops.LOE
            },
            path(condition.path),
            ConstantImpl.create(condition.value),
        )
        is Condition.Like -> {
            val path = path(condition.path)
            Expressions.booleanOperation(
                Ops.LIKE_ESCAPE,
                if (condition.ignoreCase) ExpressionUtils.operation(String::class.java, Ops.LOWER, path) else path,
                ConstantImpl.create(if (condition.ignoreCase) condition.pattern.lowercase() else condition.pattern),
                ConstantImpl.create(Condition.ESCAPE),
            )
        }
        is Condition.In ->
            if (condition.negated) {
                ExpressionUtils.notIn(path(condition.path), condition.values)
            } else {
                ExpressionUtils.`in`(path(condition.path), condition.values)
            }
        is Condition.IsNull ->
            if (condition.negated) ExpressionUtils.isNotNull(path(condition.path)) else ExpressionUtils.isNull(path(condition.path))
        Condition.AlwaysFalse -> Expressions.booleanTemplate("1 = 0")
    }
}
