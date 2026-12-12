package io.github.querydslkotlindsl.sample.book.application.query

import io.github.querydslkotlindsl.sample.book.domain.BookStatus
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import java.time.LocalDate

/**
 * Read side. Returns read models (not aggregates) straight from the database; the query implementation lives in
 * infrastructure. Nothing here changes state, so it does not go through the domain model.
 */
interface BookQueries {
    fun search(condition: BookSearchCondition, pageable: Pageable): Page<BookSummary>
    fun newArrivals(limit: Long): List<BookSummary>
    fun authorSales(): List<AuthorSales>
}

/** Every field is optional. A null field is simply not used as a condition. */
data class BookSearchCondition(
    val keyword: String? = null,
    val authorName: String? = null,
    val status: BookStatus? = null,
    val minPrice: Int? = null,
    val maxPrice: Int? = null,
    val publishedFrom: LocalDate? = null,
)

data class BookSummary(
    val id: Long,
    val title: String,
    val authorName: String,
    val price: Int,
    val status: BookStatus,
    val publishedAt: LocalDate,
)

data class AuthorSales(
    val authorName: String,
    val bookCount: Long,
    val averagePrice: Double,
    val latestPublishedAt: LocalDate,
)
