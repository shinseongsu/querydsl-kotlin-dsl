package io.github.querydslkotlindsl.jpa

import io.github.querydslkotlindsl.jpa.Status.ACTIVE
import io.github.querydslkotlindsl.jpa.Status.DELETED
import io.github.querydslkotlindsl.jpa.Status.PENDING
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import java.time.LocalDate

@DataJpaTest
class JpaRepositoryExtensionsTest(
    bookRepository: BookRepository,
    authorRepository: AuthorRepository,
) : FunSpec({

    fun List<Book>.titles() = map { it.title }

    beforeEach {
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

    afterEach {
        bookRepository.deleteAll()
        authorRepository.deleteAll()
    }

    test("findAll with conditions and sort") {
        val books = bookRepository.findAll {
            Book::price gt 10000
            Book::status eq ACTIVE
            orderBy(Book::createdAt.desc())
        }
        books.titles() shouldContainExactly listOf("Kotlin in Action")
    }

    context("optional search filters") {
        fun search(keyword: String?, status: Status?, minPrice: Int?) = bookRepository.findAll {
            Book::title containsIgnoreCase keyword
            Book::status eq status
            Book::price ge minPrice
            orderBy(Book::price.asc())
        }.titles()

        test("no filter returns everything") {
            search(null, null, null) shouldContainExactly
                listOf("Spring 50% off", "JPA Basics", "Old Book", "Kotlin in Action")
        }
        test("only the given filters are applied") {
            search("KOTLIN", null, null) shouldContainExactly listOf("Kotlin in Action")
            search(null, PENDING, null) shouldContainExactly listOf("JPA Basics")
            search(null, ACTIVE, 10000) shouldContainExactly listOf("Kotlin in Action")
        }
    }

    test("contains treats % as a literal") {
        bookRepository.findAll { Book::title contains "50%" }.titles() shouldContainExactly listOf("Spring 50% off")
        bookRepository.findAll { Book::title contains "%%" }.shouldBeEmpty()
    }

    test("a nested path inside or keeps books without an author (LEFT JOIN)") {
        val books = bookRepository.findAll {
            or {
                Book::author / Author::name eq "lee"
                Book::status eq DELETED
            }
            orderBy(Book::createdAt.asc())
        }
        books.titles() shouldContainExactly listOf("Old Book", "Spring 50% off")
    }

    test("isIn, empty isIn, isNull, not, between") {
        bookRepository.findAll { Book::status isIn listOf(ACTIVE, PENDING) } shouldHaveSize 3
        bookRepository.findAll { Book::status isIn emptyList() }.shouldBeEmpty()
        bookRepository.findAll { Book::author.isNull() }.titles() shouldContainExactly listOf("Old Book")
        bookRepository.findAll { not { Book::status eq DELETED } } shouldHaveSize 3
        bookRepository.findAll {
            Book::price.between(10000, 20000)
            orderBy(Book::price.asc())
        }.titles() shouldContainExactly listOf("JPA Basics", "Old Book")
    }

    test("paging uses the block's sort unless the Pageable has one") {
        val page = bookRepository.findAll(PageRequest.of(0, 2)) {
            Book::status ne DELETED
            orderBy(Book::price.desc())
        }
        page.totalElements shouldBe 3
        page.content.titles() shouldContainExactly listOf("Kotlin in Action", "JPA Basics")

        val byTitle = bookRepository.findAll(PageRequest.of(0, 2, Sort.by("title"))) { Book::status ne DELETED }
        byTitle.content.titles() shouldContainExactly listOf("JPA Basics", "Kotlin in Action")
    }

    test("sort by a nested path") {
        val books = bookRepository.findAll {
            Book::author.isNotNull()
            orderBy((Book::author / Author::name).desc(), Book::price.asc())
        }
        books.titles() shouldContainExactly listOf("Spring 50% off", "JPA Basics", "Kotlin in Action")
    }

    test("findOne, findFirst, count, exists") {
        bookRepository.findOne { Book::status eq PENDING }?.title shouldBe "JPA Basics"
        bookRepository.findOne { Book::title eq "nothing" }.shouldBeNull()
        bookRepository.findFirst { orderBy(Book::price.desc()) }?.title shouldBe "Kotlin in Action"
        bookRepository.count { Book::author / Author::name eq "kim" } shouldBe 2
        bookRepository.exists { Book::price lt 10000 } shouldBe true
        bookRepository.exists { Book::price gt 100000 } shouldBe false
    }
})
