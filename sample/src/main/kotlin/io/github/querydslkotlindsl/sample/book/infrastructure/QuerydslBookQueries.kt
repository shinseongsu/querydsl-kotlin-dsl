package io.github.querydslkotlindsl.sample.book.infrastructure

import com.querydsl.jpa.impl.JPAQueryFactory
import io.github.querydslkotlindsl.sample.author.domain.Author
import io.github.querydslkotlindsl.sample.book.application.query.AuthorSales
import io.github.querydslkotlindsl.sample.book.application.query.BookQueries
import io.github.querydslkotlindsl.sample.book.application.query.BookSearchCondition
import io.github.querydslkotlindsl.sample.book.application.query.BookSummary
import io.github.querydslkotlindsl.sample.book.domain.Book
import io.github.querydslkotlindsl.sample.book.domain.BookStatus
import io.github.querydslkotlindsl.querydsl.select
import io.github.querydslkotlindsl.querydsl.selectPage
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

@Repository
@Transactional(readOnly = true)
class QuerydslBookQueries(private val queryFactory: JPAQueryFactory) : BookQueries {

    override fun search(condition: BookSearchCondition, pageable: Pageable): Page<BookSummary> =
        queryFactory.selectPage<Book, BookSummary>(pageable) {
            val author = join(Author::id, on = Book::authorId)
            select(
                col(Book::id), col(Book::title), author(Author::name),
                col(Book::price), col(Book::status), col(Book::publishedAt),
            )
            Book::title containsIgnoreCase condition.keyword
            author(Author::name) eq condition.authorName
            Book::status eq condition.status
            Book::price.between(condition.minPrice, condition.maxPrice)
            Book::publishedAt ge condition.publishedFrom
            orderBy(Book::publishedAt.desc(), Book::id.desc())
        }

    override fun newArrivals(limit: Long): List<BookSummary> =
        queryFactory.select<Book, BookSummary> {
            val author = join(Author::id, on = Book::authorId)
            select(
                col(Book::id), col(Book::title), author(Author::name),
                col(Book::price), col(Book::status), col(Book::publishedAt),
            )
            Book::status eq BookStatus.ON_SALE
            orderBy(Book::publishedAt.desc())
            limit(limit)
        }.fetch()

    override fun authorSales(): List<AuthorSales> =
        queryFactory.select<Book, AuthorSales> {
            val author = join(Author::id, on = Book::authorId)
            select(author(Author::name), count(), avg(Book::price), max(Book::publishedAt))
            Book::status ne BookStatus.DISCONTINUED
            groupBy(author(Author::name))
            orderBy(author(Author::name).asc())
        }.fetch()
}
