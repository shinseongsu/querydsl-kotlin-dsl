package io.github.querydslkotlindsl.jpa

import io.github.querydslkotlindsl.WhereScope
import io.github.querydslkotlindsl.where
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageImpl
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
    // Not Pageable.unpaged(sort): that only exists from Spring Data 3.2, and this code also builds for Spring Boot 2.
    if (pageable.isUnpaged) return PageImpl(findAll(spec.toSpecification(), sort))
    return findAll(spec.toSpecification(), PageRequest.of(pageable.pageNumber, pageable.pageSize, sort))
}

/** Exactly zero or one result; throws if more than one row matches. */
fun <T : Any> JpaSpecificationExecutor<T>.findOne(block: WhereScope<T>.() -> Unit): T? =
    findOne(where(block).toSpecification()).orElse(null)

/**
 * First row by the block's `orderBy(...)`, or null.
 *
 * Runs as a one-row page because `JpaSpecificationExecutor.findBy` only exists from Spring Data JPA 3.0 and this
 * code also builds for Spring Boot 2. When a row matches, Spring Data also runs a count query for the page.
 */
fun <T : Any> JpaSpecificationExecutor<T>.findFirst(block: WhereScope<T>.() -> Unit): T? {
    val spec = where(block)
    return findAll(spec.toSpecification(), PageRequest.of(0, 1, spec.toSort())).content.firstOrNull()
}

fun <T : Any> JpaSpecificationExecutor<T>.count(block: WhereScope<T>.() -> Unit): Long =
    count(where(block).toSpecification())

fun <T : Any> JpaSpecificationExecutor<T>.exists(block: WhereScope<T>.() -> Unit): Boolean =
    exists(where(block).toSpecification())
