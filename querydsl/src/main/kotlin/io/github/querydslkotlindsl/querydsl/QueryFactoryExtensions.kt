package io.github.querydslkotlindsl.querydsl

import com.querydsl.core.types.Expression
import com.querydsl.core.types.ExpressionUtils
import com.querydsl.core.types.Ops
import com.querydsl.core.types.Order
import com.querydsl.core.types.OrderSpecifier
import com.querydsl.core.types.Projections
import com.querydsl.core.types.dsl.Expressions
import com.querydsl.core.types.dsl.PathBuilder
import com.querydsl.jpa.impl.JPAQuery
import com.querydsl.jpa.impl.JPAQueryFactory
import io.github.querydslkotlindsl.Direction
import io.github.querydslkotlindsl.PropertyPath
import io.github.querydslkotlindsl.Selection
import io.github.querydslkotlindsl.SortOrder
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import java.lang.reflect.Modifier

/**
 * Entity query without Q classes. Returns a normal [JPAQuery], so `.fetch()`, `.fetchOne()`, `.fetchFirst()` and
 * any further QueryDSL calls work as usual.
 */
inline fun <reified T : Any> JPAQueryFactory.selectFrom(block: QueryScope<T>.() -> Unit): JPAQuery<T> =
    selectFrom(T::class.java, QueryScope(T::class.java).apply(block))

/**
 * Projection query: `select<Book, BookRow> { select(col(Book::title), ...) }`.
 * One column -> R is that column's type. Several -> R's constructor with that many parameters (e.g. a data class).
 */
inline fun <reified T : Any, reified R : Any> JPAQueryFactory.select(block: QueryScope<T>.() -> Unit): JPAQuery<R> =
    select(T::class.java, R::class.java, QueryScope(T::class.java).apply(block))

/**
 * Entity page: content query + count query. The count query has the same joins and conditions, but no fetch join
 * and no sort. The sort in [pageable] wins; if it has none, `orderBy(...)` from the block is used.
 */
inline fun <reified T : Any> JPAQueryFactory.selectPage(pageable: Pageable, block: QueryScope<T>.() -> Unit): Page<T> =
    selectPage(T::class.java, null, pageable, QueryScope(T::class.java).apply(block))

/** Projection page: `selectPage<Book, BookRow>(pageable) { select(...) }`. Counts rows of the root entity. */
@JvmName("selectPageAs")
inline fun <reified T : Any, reified R : Any> JPAQueryFactory.selectPage(
    pageable: Pageable,
    block: QueryScope<T>.() -> Unit,
): Page<R> = selectPage(T::class.java, R::class.java, pageable, QueryScope(T::class.java).apply(block))

@PublishedApi
internal fun <T : Any> JPAQueryFactory.selectFrom(type: Class<T>, scope: QueryScope<T>): JPAQuery<T> {
    require(scope.selections.isEmpty()) { "selectFrom returns the entity; use select<${type.simpleName}, R> { select(...) }" }
    return QueryAssembler(this, type, scope).query(null)
}

@PublishedApi
internal fun <T : Any, R : Any> JPAQueryFactory.select(type: Class<T>, resultType: Class<R>, scope: QueryScope<T>): JPAQuery<R> {
    require(scope.selections.isNotEmpty()) { "select<${type.simpleName}, ${resultType.simpleName}> needs select(...) in the block" }
    return QueryAssembler(this, type, scope).query(resultType)
}

@PublishedApi
internal fun <T : Any, R> JPAQueryFactory.selectPage(type: Class<T>, resultType: Class<*>?, pageable: Pageable, scope: QueryScope<T>): Page<R> {
    if (resultType == null) {
        require(scope.selections.isEmpty()) { "selectPage<${type.simpleName}> returns the entity; use selectPage<${type.simpleName}, R> for select(...)" }
    } else {
        require(scope.selections.isNotEmpty()) { "selectPage<${type.simpleName}, ${resultType.simpleName}> needs select(...) in the block" }
    }
    require(scope.groupBys.isEmpty()) { "selectPage does not support group by" }
    require(scope.offset == null && scope.limit == null) { "selectPage takes offset/limit from the Pageable" }
    val assembler = QueryAssembler(this, type, scope)
    val content = assembler.query<R>(resultType, pageable).fetch()
    return PageImpl(content, pageable, assembler.count())
}

internal object JpqlNames {
    private val KEYWORDS = setOf(
        "all", "and", "any", "as", "asc", "avg", "between", "by", "case", "count", "delete", "desc", "distinct",
        "else", "empty", "end", "entry", "escape", "exists", "false", "fetch", "from", "group", "having", "in",
        "index", "inner", "is", "join", "key", "left", "like", "max", "member", "min", "new", "not", "null",
        "object", "of", "on", "or", "order", "outer", "select", "set", "size", "some", "sum", "then", "true",
        "type", "update", "value", "when", "where", "with",
    )

    /** `Book` -> `book` (same as a Q class's default variable). JPQL keywords get a suffix: `Order` -> `order1`. */
    fun variable(name: String): String {
        val variable = name.replaceFirstChar { it.lowercaseChar() }
        return if (variable.lowercase() in KEYWORDS) "${variable}1" else variable
    }
}

internal class QueryAssembler<T : Any>(
    private val factory: JPAQueryFactory,
    type: Class<T>,
    private val scope: QueryScope<T>,
) {
    private val root = PathBuilder(type, scope.rootAlias)
    private val associationAliases = linkedMapOf<PropertyPath<*, *>, PathBuilder<*>>()
    private val entityAliases = linkedMapOf<String, PathBuilder<*>>()
    private val builder = QuerydslPredicateBuilder(root, associationAliases, entityAliases)
    private val spec = scope.build()

    @Suppress("UNCHECKED_CAST")
    fun <R> query(resultType: Class<*>?, pageable: Pageable? = null): JPAQuery<R> {
        val query = base(fetchJoins = true)
        if (scope.groupBys.isNotEmpty()) query.groupBy(*scope.groupBys.map(builder::path).toTypedArray())

        val orders = if (pageable != null && pageable.sort.isSorted) {
            pageable.sort.map { SortOrder(PropertyPath<T, Any?>(it.property.split('.')), if (it.isAscending) Direction.ASC else Direction.DESC) }.toList()
        } else {
            spec.orders
        }
        if (orders.isNotEmpty()) query.orderBy(*orders.map(::orderSpecifier).toTypedArray())

        if (pageable != null && pageable.isPaged) {
            query.offset(pageable.offset).limit(pageable.pageSize.toLong())
        } else {
            scope.offset?.let { query.offset(it) }
            scope.limit?.let { query.limit(it) }
        }

        val selections = scope.selections
        return when {
            selections.isEmpty() -> query.select(root)
            selections.size == 1 -> query.select(expression(selections.single()))
            else -> query.select(Projections.constructor(resultType as Class<Any>, constructorTypes(resultType, selections.size), *selections.map(::expression).toTypedArray()))
        } as JPAQuery<R>
    }

    fun count(): Long = base(fetchJoins = false).select(root.count()).fetchOne() ?: 0L

    @Suppress("UNCHECKED_CAST")
    private fun base(fetchJoins: Boolean): JPAQuery<*> {
        associationAliases.clear()
        entityAliases.clear()
        val query: JPAQuery<*> = factory.query().from(root)
        for (join in scope.joins) {
            val alias = PathBuilder(join.entityType as Class<Any>, join.alias)
            when (join) {
                is AssociationJoin -> {
                    val names = join.path.names
                    val parent: PathBuilder<*> = if (names.size == 1) {
                        join.path.alias?.let { entityAliases.getValue(it) } ?: root
                    } else {
                        builder.path(PropertyPath<T, Any?>(names.dropLast(1), join.path.alias))
                    }
                    val target = parent.get(names.last(), join.entityType) as PathBuilder<Any>
                    when (join.joinType) {
                        JoinType.INNER -> query.innerJoin(target, alias)
                        JoinType.LEFT -> query.leftJoin(target, alias)
                    }
                    if (join.fetch && fetchJoins) query.fetchJoin()
                    associationAliases[join.path] = alias
                }
                is EntityJoin -> {
                    when (join.joinType) {
                        JoinType.INNER -> query.innerJoin(alias)
                        JoinType.LEFT -> query.leftJoin(alias)
                    }
                    entityAliases[join.alias] = alias
                    query.on(Expressions.booleanOperation(Ops.EQ, builder.path(join.target), builder.path(join.source)))
                }
            }
        }
        spec.condition?.let { query.where(builder.build(it)) }
        return query
    }

    @Suppress("UNCHECKED_CAST")
    private fun orderSpecifier(order: SortOrder) = OrderSpecifier(
        if (order.direction == Direction.ASC) Order.ASC else Order.DESC,
        builder.path(order.path) as Expression<Comparable<Any>>,
    )

    private fun expression(selection: Selection): Expression<*> = when (selection) {
        is PropertyPath<*, *> -> builder.path(selection)
        is Aggregate -> {
            val path = selection.path?.let(builder::path)
            when (selection.function) {
                Aggregate.Function.COUNT -> if (path == null) root.count() else ExpressionUtils.operation(java.lang.Long::class.java, Ops.AggOps.COUNT_AGG, path)
                Aggregate.Function.COUNT_DISTINCT -> ExpressionUtils.operation(java.lang.Long::class.java, Ops.AggOps.COUNT_DISTINCT_AGG, path!!)
                Aggregate.Function.SUM -> aggregate("sum", path!!)
                Aggregate.Function.AVG -> aggregate("avg", path!!)
                Aggregate.Function.MIN -> aggregate("min", path!!)
                Aggregate.Function.MAX -> aggregate("max", path!!)
            }
        }
        else -> error("unsupported selection: $selection")
    }

    // A template, not Ops.AggOps.SUM_AGG etc.: those check that the argument is typed Number/Comparable, and these
    // paths are untyped. The JPQL is the same.
    private fun aggregate(function: String, path: Expression<*>): Expression<Any> =
        Expressions.template(Any::class.java, "$function({0})", path)

    private fun constructorTypes(type: Class<*>, arity: Int): Array<Class<*>> {
        val candidates = type.declaredConstructors.filter { !it.isSynthetic && it.parameterCount == arity && Modifier.isPublic(it.modifiers) }
        require(candidates.size == 1) {
            "${type.simpleName} needs exactly one public constructor with $arity parameters for this select (found ${candidates.size})"
        }
        return candidates.single().parameterTypes
    }
}
