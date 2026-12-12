package io.github.querydslkotlindsl.querydsl

import com.querydsl.jpa.impl.JPAQueryFactory
import io.github.querydslkotlindsl.querydsl.Status.ACTIVE
import io.github.querydslkotlindsl.querydsl.Status.DELETED
import io.github.querydslkotlindsl.querydsl.Status.PENDING
import jakarta.persistence.EntityManager
import org.hibernate.Hibernate
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

data class BookRow(val title: String, val authorName: String?)
data class AuthorStat(val name: String, val count: Long, val total: Long)

/** The JPAQueryFactory DSL. No Q class is referenced anywhere in this file. */
@DataJpaTest
class QueryFactoryDslTest @Autowired constructor(
    private val bookRepository: BookRepository,
    private val authorRepository: AuthorRepository,
    private val orderRepository: OrderRepository,
    private val queryFactory: JPAQueryFactory,
    private val em: EntityManager,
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
        em.flush()
        em.clear()
    }

    private fun List<Book>.titles() = map { it.title }

    @Test
    fun `selectFrom with fetch join, conditions, sort, limit`() {
        val books = queryFactory.selectFrom<Book> {
            leftJoin(Book::author, fetch = true)
            Book::price gt 10000
            Book::status ne DELETED
            orderBy(Book::createdAt.desc())
            limit(10)
        }.fetch()

        assertEquals(listOf("JPA Basics", "Kotlin in Action"), books.titles())
        assertTrue(books.all { Hibernate.isInitialized(it.author) })
    }

    @Test
    fun `nested path in or uses the left join`() {
        val books = queryFactory.selectFrom<Book> {
            leftJoin(Book::author)
            or {
                Book::author / Author::name eq "lee"
                Book::status eq DELETED
            }
            orderBy(Book::createdAt.asc())
        }.fetch()
        assertEquals(listOf("Old Book", "Spring 50% off"), books.titles())
    }

    @Test
    fun `result is a plain JPAQuery`() {
        val query = queryFactory.selectFrom<Book> { orderBy(Book::price.desc()) }
            .where(com.querydsl.core.types.dsl.Expressions.TRUE.isTrue) // any further QueryDSL call
        assertEquals(4, query.fetch().size)
        assertEquals("Kotlin in Action", query.fetchFirst()?.title) // QueryDSL's fetchFirst sets limit 1 on the query
    }

    @Test
    fun `projection into a data class`() {
        val rows = queryFactory.select<Book, BookRow> {
            leftJoin(Book::author)
            select(col(Book::title), Book::author / Author::name)
            Book::price ge 15000
            orderBy(Book::price.asc())
        }.fetch()
        assertEquals(
            listOf(BookRow("JPA Basics", "kim"), BookRow("Old Book", null), BookRow("Kotlin in Action", "kim")),
            rows,
        )
    }

    @Test
    fun `single column`() {
        val titles = queryFactory.select<Book, String> {
            select(col(Book::title))
            Book::status eq ACTIVE
            orderBy(Book::title.asc())
        }.fetch()
        assertEquals(listOf("Kotlin in Action", "Spring 50% off"), titles)
    }

    @Test
    fun `group by with aggregates`() {
        val stats = queryFactory.select<Book, AuthorStat> {
            join(Book::author)
            select(Book::author / Author::name, count(), sum(Book::price))
            groupBy(Book::author / Author::name)
            orderBy((Book::author / Author::name).asc())
        }.fetch()
        assertEquals(listOf(AuthorStat("kim", 2, 45000), AuthorStat("lee", 1, 8000)), stats)
    }

    @Test
    fun `page with count query`() {
        val page = queryFactory.selectPage<Book>(PageRequest.of(0, 2)) {
            leftJoin(Book::author, fetch = true)
            Book::status ne DELETED
            orderBy(Book::price.desc())
        }
        assertEquals(3, page.totalElements)
        assertEquals(2, page.totalPages)
        assertEquals(listOf("Kotlin in Action", "JPA Basics"), page.content.titles())

        val byNestedSort = queryFactory.selectPage<Book>(PageRequest.of(0, 10, Sort.by("author.name", "price"))) {
            join(Book::author)
        }
        assertEquals(listOf("JPA Basics", "Kotlin in Action", "Spring 50% off"), byNestedSort.content.titles())
    }

    @Test
    fun `entity named after a JPQL keyword`() {
        orderRepository.saveAll(listOf(Order(100), Order(300)))
        val orders = queryFactory.selectFrom<Order> {
            Order::amount gt 200
        }.fetch()
        assertEquals(listOf(300), orders.map { it.amount })
    }
}
