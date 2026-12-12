package io.github.querydslkotlindsl.querydsl

import com.querydsl.jpa.impl.JPAQueryFactory
import io.github.querydslkotlindsl.querydsl.QBook.Companion.book
import io.github.querydslkotlindsl.querydsl.Status.ACTIVE
import io.github.querydslkotlindsl.querydsl.Status.DELETED
import io.github.querydslkotlindsl.querydsl.Status.PENDING
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.data.domain.PageRequest
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@DataJpaTest
class QuerydslExtensionsTest @Autowired constructor(
    private val bookRepository: BookRepository,
    private val authorRepository: AuthorRepository,
    private val queryFactory: JPAQueryFactory,
) {
    @BeforeEach
    fun setUp() {
        val kim = authorRepository.save(Author("kim"))
        val lee = authorRepository.save(Author("lee"))
        bookRepository.saveAll(
            listOf(
                Book("Kotlin in Action", 30000, ACTIVE, LocalDate.of(2026, 1, 1), kim),
                Book("Spring 50% off", 8000, ACTIVE, LocalDate.of(2026, 2, 1), lee),
                Book("JPA Basics", 15000, PENDING, LocalDate.of(2026, 3, 1), kim),
                Book("Old Book", 20000, DELETED, LocalDate.of(2025, 1, 1), null),
            ),
        )
    }

    private fun List<Book>.titles() = map { it.title }

    // ---- repository (QuerydslPredicateExecutor) ----

    @Test
    fun `the example from the design`() {
        val books = bookRepository.findAll {
            Book::price gt 10000
            Book::status eq ACTIVE
            orderBy(Book::createdAt.desc())
        }
        assertEquals(listOf("Kotlin in Action"), books.titles())
    }

    @Test
    fun `optional filters, like escaping, in, null`() {
        val keyword: String? = null
        assertEquals(4, bookRepository.findAll { Book::title contains keyword }.size)
        assertEquals(listOf("Spring 50% off"), bookRepository.findAll { Book::title contains "50%" }.titles())
        assertEquals(listOf("Kotlin in Action"), bookRepository.findAll { Book::title containsIgnoreCase "KOTLIN" }.titles())
        assertEquals(3, bookRepository.findAll { Book::status isIn listOf(ACTIVE, PENDING) }.size)
        assertEquals(0, bookRepository.findAll { Book::status isIn emptyList() }.size)
        assertEquals(listOf("Old Book"), bookRepository.findAll { Book::author.isNull() }.titles())
        assertEquals(3, bookRepository.findAll { not { Book::status eq DELETED } }.size)
    }

    @Test
    fun `paging, findOne, findFirst, count, exists`() {
        val page = bookRepository.findAll(PageRequest.of(0, 2)) {
            Book::status ne DELETED
            orderBy(Book::price.desc())
        }
        assertEquals(3, page.totalElements)
        assertEquals(listOf("Kotlin in Action", "JPA Basics"), page.content.titles())
        assertEquals("JPA Basics", bookRepository.findOne { Book::status eq PENDING }?.title)
        assertNull(bookRepository.findOne { Book::title eq "nothing" })
        assertEquals("Kotlin in Action", bookRepository.findFirst { orderBy(Book::price.desc()) }?.title)
        assertEquals(2, bookRepository.count { Book::author / Author::name eq "kim" })
        assertTrue(bookRepository.exists { Book::price lt 10000 })
        assertFalse(bookRepository.exists { Book::price gt 100000 })
    }

    // ---- JPAQueryFactory ----

    @Test
    fun `filter on a hand-written query`() {
        val books = queryFactory.selectFrom(book)
            .filter(book) {
                Book::price.between(10000, 30000)
                Book::status ne DELETED
                orderBy(Book::price.asc())
            }
            .fetch()
        assertEquals(listOf("JPA Basics", "Kotlin in Action"), books.titles())
    }

    @Test
    fun `predicate mixed with plain QueryDSL conditions`() {
        val keyword: String? = null
        val books = queryFactory.selectFrom(book)
            .where(
                book.status.eq(ACTIVE),
                book.predicate { Book::title contains keyword },   // null -> no condition
            )
            .orderBy(book.price.desc())
            .fetch()
        assertEquals(listOf("Kotlin in Action", "Spring 50% off"), books.titles())
    }

    @Test
    fun `nested path with an explicit left join`() {
        val books = queryFactory.selectFrom(book)
            .leftJoin(book.author).fetchJoin()
            .filter(book) {
                Book::author / Author::name eq "kim"
                orderBy(Book::price.asc())
            }
            .fetch()
        assertEquals(listOf("JPA Basics", "Kotlin in Action"), books.titles())
    }
}
