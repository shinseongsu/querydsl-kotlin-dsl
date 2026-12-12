package io.github.querydslkotlindsl.jpa

import io.github.querydslkotlindsl.WhereScope
import io.github.querydslkotlindsl.where
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaSpecificationExecutor

/**
 * DSL queries on any repository that extends [JpaSpecificationExecutor].
 *
 * ```
 * interface BookRepository : JpaRepository<Book, Long>, JpaSpecificationExecutor<Book>
 *
 * bookRepository.findAll {
 *     Book::price gt 10000
 *     Book::status eq ACTIVE
 *     orderBy(Book::createdAt.desc())
 * }
 * ```
 */
fun <T : Any> JpaSpecificationExecutor<T>.findAll(block: WhereScope<T>.() -> Unit): List<T> {
    val spec = where(block)
    return findAll(spec.toSpecification(), spec.toSort())
}

/** Paged query. The sort in [pageable] wins; if it has none, `orderBy(...)` from the block is used. */
fun <T : Any> JpaSpecificationExecutor<T>.findAll(pageable: Pageable, block: WhereScope<T>.() -> Unit): Page<T> {
    val spec = where(block)
    val sort = if (pageable.sort.isSorted) pageable.sort else spec.toSort()
    val paging = if (pageable.isPaged) PageRequest.of(pageable.pageNumber, pageable.pageSize, sort) else Pageable.unpaged(sort)
    return findAll(spec.toSpecification(), paging)
}

/** Exactly zero or one result; throws if more than one row matches. */
fun <T : Any> JpaSpecificationExecutor<T>.findOne(block: WhereScope<T>.() -> Unit): T? =
    findOne(where(block).toSpecification()).orElse(null)

/** First row by the block's `orderBy(...)`, or null. */
fun <T : Any> JpaSpecificationExecutor<T>.findFirst(block: WhereScope<T>.() -> Unit): T? {
    val spec = where(block)
    return findBy(spec.toSpecification()) { it.sortBy(spec.toSort()).firstValue() }
}

fun <T : Any> JpaSpecificationExecutor<T>.count(block: WhereScope<T>.() -> Unit): Long =
    count(where(block).toSpecification())

fun <T : Any> JpaSpecificationExecutor<T>.exists(block: WhereScope<T>.() -> Unit): Boolean =
    exists(where(block).toSpecification())
