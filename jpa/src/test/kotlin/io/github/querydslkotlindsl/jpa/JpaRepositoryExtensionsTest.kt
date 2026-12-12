package io.github.querydslkotlindsl.jpa

import io.github.querydslkotlindsl.jpa.Status.ACTIVE
import io.github.querydslkotlindsl.jpa.Status.DELETED
import io.github.querydslkotlindsl.jpa.Status.PENDING
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@DataJpaTest
class JpaRepositoryExtensionsTest @Autowired constructor(
    private val bookRepository: BookRepository,
    private val authorRepository: AuthorRepository,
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
    fun `optional search filters - null skips`() {
        fun search(keyword: String?, status: Status?, minPrice: Int?) = bookRepository.findAll {
            Book::title containsIgnoreCase keyword
            Book::status eq status
            Book::price ge minPrice
            orderBy(Book::price.asc())
        }.titles()

        assertEquals(listOf("Spring 50% off", "JPA Basics", "Old Book", "Kotlin in Action"), search(null, null, null))
        assertEquals(listOf("Kotlin in Action"), search("KOTLIN", null, null))
        assertEquals(listOf("JPA Basics", "Kotlin in Action"), search(null, null, 15000).filter { it != "Old Book" })
        assertEquals(listOf("JPA Basics"), search(null, PENDING, null))
    }

    @Test
    fun `contains treats percent as a literal`() {
        assertEquals(listOf("Spring 50% off"), bookRepository.findAll { Book::title contains "50%" }.titles())
        assertEquals(emptyList(), bookRepository.findAll { Book::title contains "%%" }.titles())
    }

    @Test
    fun `or with nested path keeps rows without author (LEFT JOIN)`() {
        val books = bookRepository.findAll {
            or {
                Book::author / Author::name eq "lee"
                Book::status eq DELETED
            }
            orderBy(Book::createdAt.asc())
        }
        assertEquals(listOf("Old Book", "Spring 50% off"), books.titles())
    }

    @Test
    fun `isIn, empty isIn, isNull, not, between`() {
        assertEquals(3, bookRepository.findAll { Book::status isIn listOf(ACTIVE, PENDING) }.size)
        assertEquals(0, bookRepository.findAll { Book::status isIn emptyList() }.size)
        assertEquals(listOf("Old Book"), bookRepository.findAll { Book::author.isNull() }.titles())
        assertEquals(3, bookRepository.findAll { not { Book::status eq DELETED } }.size)
        assertEquals(
            listOf("JPA Basics", "Old Book"),
            bookRepository.findAll {
                Book::price.between(10000, 20000)
                orderBy(Book::price.asc())
            }.titles(),
        )
    }

    @Test
    fun `paging uses block sort unless pageable has one`() {
        val page = bookRepository.findAll(PageRequest.of(0, 2)) {
            Book::status ne DELETED
            orderBy(Book::price.desc())
        }
        assertEquals(3, page.totalElements)
        assertEquals(listOf("Kotlin in Action", "JPA Basics"), page.content.titles())

        val byTitle = bookRepository.findAll(PageRequest.of(0, 2, Sort.by("title"))) { Book::status ne DELETED }
        assertEquals(listOf("JPA Basics", "Kotlin in Action"), byTitle.content.titles())
    }

    @Test
    fun `sort by nested path`() {
        val books = bookRepository.findAll {
            Book::author.isNotNull()
            orderBy((Book::author / Author::name).desc(), Book::price.asc())
        }
        assertEquals(listOf("Spring 50% off", "JPA Basics", "Kotlin in Action"), books.titles())
    }

    @Test
    fun `findOne, findFirst, count, exists`() {
        assertEquals("JPA Basics", bookRepository.findOne { Book::status eq PENDING }?.title)
        assertNull(bookRepository.findOne { Book::title eq "nothing" })
        assertEquals("Kotlin in Action", bookRepository.findFirst { orderBy(Book::price.desc()) }?.title)
        assertEquals(2, bookRepository.count { Book::author / Author::name eq "kim" })
        assertTrue(bookRepository.exists { Book::price lt 10000 })
        assertFalse(bookRepository.exists { Book::price gt 100000 })
    }
}
