package io.github.querydslkotlindsl.querydsl

import com.querydsl.core.types.EntityPath
import com.querydsl.core.types.Predicate
import com.querydsl.jpa.JPQLQuery
import io.github.querydslkotlindsl.WhereScope
import io.github.querydslkotlindsl.where
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.data.querydsl.QuerydslPredicateExecutor
import org.springframework.data.querydsl.SimpleEntityPathResolver
import java.util.concurrent.ConcurrentHashMap

// ---------------------------------------------------------------------------------------------------------------
// 1) Inside hand-written QueryDSL (JPAQueryFactory). Adopt it one query at a time.
// ---------------------------------------------------------------------------------------------------------------

/**
 * Applies the block's conditions (WHERE) and `orderBy(...)` to an existing QueryDSL query.
 *
 * ```
 * queryFactory.selectFrom(book)
 *     .leftJoin(book.author).fetchJoin()
 *     .filter(book) {
 *         Book::price gt 10000
 *         Book::status eq status      // null -> skipped
 *         orderBy(Book::createdAt.desc())
 *     }
 *     .fetch()
 * ```
 */
fun <T, Q : JPQLQuery<*>> Q.filter(root: EntityPath<T>, block: WhereScope<T>.() -> Unit): Q {
    val spec = where(block)
    spec.toPredicateOrNull(root)?.let { where(it) }
    if (spec.orders.isNotEmpty()) orderBy(*spec.toOrderSpecifiers(root))
    return this
}

/**
 * Only the conditions, as a predicate to put next to other QueryDSL conditions. Null when every condition was skipped.
 *
 * ```
 * .where(book.author.id.eq(authorId), book.predicate { Book::title contains keyword })
 * ```
 */
fun <T> EntityPath<T>.predicate(block: WhereScope<T>.() -> Unit): Predicate? = where(block).toPredicateOrNull(this)

// ---------------------------------------------------------------------------------------------------------------
// 2) On repositories that extend QuerydslPredicateExecutor.
// ---------------------------------------------------------------------------------------------------------------

private val rootPaths = ConcurrentHashMap<Class<*>, EntityPath<*>>()

/** The Q class root (`QBook.book`) Spring Data itself uses for [type]. */
@Suppress("UNCHECKED_CAST")
@PublishedApi
internal fun <T> rootPathOf(type: Class<T>): EntityPath<T> =
    rootPaths.getOrPut(type) { SimpleEntityPathResolver.INSTANCE.createPath(type) } as EntityPath<T>

inline fun <reified T : Any> QuerydslPredicateExecutor<T>.findAll(block: WhereScope<T>.() -> Unit): List<T> {
    val root = rootPathOf(T::class.java)
    val spec = where(block)
    return findAll(spec.toPredicate(root), *spec.toOrderSpecifiers(root)).toList()
}

/** Paged query. The sort in [pageable] wins; if it has none, `orderBy(...)` from the block is used. */
inline fun <reified T : Any> QuerydslPredicateExecutor<T>.findAll(
    pageable: Pageable,
    noinline block: WhereScope<T>.() -> Unit,
): Page<T> {
    val spec = where(block)
    val sort = if (pageable.sort.isSorted) pageable.sort else spec.toSort()
    val predicate = spec.toPredicate(rootPathOf(T::class.java))
    // Not Pageable.unpaged(sort): that only exists from Spring Data 3.2, and this code also builds for Spring Boot 2.
    if (pageable.isUnpaged) return PageImpl(findAll(predicate, sort).toList())
    return findAll(predicate, PageRequest.of(pageable.pageNumber, pageable.pageSize, sort))
}

inline fun <reified T : Any> QuerydslPredicateExecutor<T>.findOne(block: WhereScope<T>.() -> Unit): T? =
    findOne(where(block).toPredicate(rootPathOf(T::class.java))).orElse(null)

inline fun <reified T : Any> QuerydslPredicateExecutor<T>.findFirst(noinline block: WhereScope<T>.() -> Unit): T? {
    val spec = where(block)
    return findBy(spec.toPredicate(rootPathOf(T::class.java))) { it.sortBy(spec.toSort()).firstValue() }
}

inline fun <reified T : Any> QuerydslPredicateExecutor<T>.count(block: WhereScope<T>.() -> Unit): Long =
    count(where(block).toPredicate(rootPathOf(T::class.java)))

inline fun <reified T : Any> QuerydslPredicateExecutor<T>.exists(block: WhereScope<T>.() -> Unit): Boolean =
    exists(where(block).toPredicate(rootPathOf(T::class.java)))

