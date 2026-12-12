package io.github.querydslkotlindsl.querydsl

import com.querydsl.jpa.impl.JPAQueryFactory
import io.github.querydslkotlindsl.querydsl.QBook.Companion.book
import io.github.querydslkotlindsl.querydsl.Status.ACTIVE
import io.github.querydslkotlindsl.querydsl.Status.DELETED
import io.github.querydslkotlindsl.querydsl.Status.PENDING
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.data.domain.PageRequest
import java.time.LocalDate

/** Conditions on Q-class based QueryDSL code and on QuerydslPredicateExecutor repositories. */
@DataJpaTest
class QuerydslExtensionsTest(
    bookRepository: BookRepository,
    authorRepository: AuthorRepository,
    queryFactory: JPAQueryFactory,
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

    context("QuerydslPredicateExecutor repository") {
        test("findAll with conditions and sort") {
            bookRepository.findAll {
                Book::price gt 10000
                Book::status eq ACTIVE
                orderBy(Book::createdAt.desc())
            }.titles() shouldContainExactly listOf("Kotlin in Action")
        }

        test("optional filters, LIKE escaping, in, null") {
            val keyword: String? = null
            bookRepository.findAll { Book::title contains keyword } shouldHaveSize 4
            bookRepository.findAll { Book::title contains "50%" }.titles() shouldContainExactly listOf("Spring 50% off")
            bookRepository.findAll { Book::title containsIgnoreCase "KOTLIN" }.titles() shouldContainExactly
                listOf("Kotlin in Action")
            bookRepository.findAll { Book::status isIn listOf(ACTIVE, PENDING) } shouldHaveSize 3
            bookRepository.findAll { Book::status isIn emptyList() }.shouldBeEmpty()
            bookRepository.findAll { Book::author.isNull() }.titles() shouldContainExactly listOf("Old Book")
            bookRepository.findAll { not { Book::status eq DELETED } } shouldHaveSize 3
        }

        test("paging, findOne, findFirst, count, exists") {
            val page = bookRepository.findAll(PageRequest.of(0, 2)) {
                Book::status ne DELETED
                orderBy(Book::price.desc())
            }
            page.totalElements shouldBe 3
            page.content.titles() shouldContainExactly listOf("Kotlin in Action", "JPA Basics")
            bookRepository.findOne { Book::status eq PENDING }?.title shouldBe "JPA Basics"
            bookRepository.findOne { Book::title eq "nothing" }.shouldBeNull()
            bookRepository.findFirst { orderBy(Book::price.desc()) }?.title shouldBe "Kotlin in Action"
            bookRepository.count { Book::author / Author::name eq "kim" } shouldBe 2
            bookRepository.exists { Book::price lt 10000 } shouldBe true
            bookRepository.exists { Book::price gt 100000 } shouldBe false
        }
    }

    context("existing Q-class QueryDSL code") {
        test("filter adds WHERE and ORDER BY to a hand-written query") {
            queryFactory.selectFrom(book)
                .filter(book) {
                    Book::price.between(10000, 30000)
                    Book::status ne DELETED
                    orderBy(Book::price.asc())
                }
                .fetch().titles() shouldContainExactly listOf("JPA Basics", "Kotlin in Action")
        }

        test("predicate mixes with plain QueryDSL conditions") {
            val keyword: String? = null
            queryFactory.selectFrom(book)
                .where(book.status.eq(ACTIVE), book.predicate { Book::title contains keyword })
                .orderBy(book.price.desc())
                .fetch().titles() shouldContainExactly listOf("Kotlin in Action", "Spring 50% off")
        }

        test("a nested path reuses an explicit left join") {
            queryFactory.selectFrom(book)
                .leftJoin(book.author).fetchJoin()
                .filter(book) {
                    Book::author / Author::name eq "kim"
                    orderBy(Book::price.asc())
                }
                .fetch().titles() shouldContainExactly listOf("JPA Basics", "Kotlin in Action")
        }
    }
})
