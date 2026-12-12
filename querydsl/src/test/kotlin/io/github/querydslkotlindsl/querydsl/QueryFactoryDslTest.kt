package io.github.querydslkotlindsl.querydsl

import com.querydsl.core.types.dsl.Expressions
import com.querydsl.jpa.impl.JPAQueryFactory
import io.github.querydslkotlindsl.querydsl.Status.ACTIVE
import io.github.querydslkotlindsl.querydsl.Status.DELETED
import io.github.querydslkotlindsl.querydsl.Status.PENDING
import io.kotest.core.spec.style.FunSpec
import io.kotest.inspectors.forAll
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.hibernate.Hibernate
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import java.time.LocalDate

data class BookRow(val title: String, val authorName: String?)
data class AuthorStat(val name: String, val count: Long, val total: Long)
data class BookRating(val title: String, val rating: Int?)
data class BookAverage(val title: String, val average: Double)

/**
 * The JPAQueryFactory DSL. No Q class is used in this file.
 * Test data is saved (committed) in beforeEach, outside the test's transaction, so every test reads it through a
 * fresh persistence context; afterEach deletes it.
 */
@DataJpaTest
class QueryFactoryDslTest(
    bookRepository: BookRepository,
    authorRepository: AuthorRepository,
    orderRepository: OrderRepository,
    reviewRepository: ReviewRepository,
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
        reviewRepository.deleteAll()
        orderRepository.deleteAll()
        bookRepository.deleteAll()
        authorRepository.deleteAll()
    }

    context("selectFrom") {
        test("fetch join, conditions, sort, limit") {
            val books = queryFactory.selectFrom<Book> {
                leftJoin(Book::author, fetch = true)
                Book::price gt 10000
                Book::status ne DELETED
                orderBy(Book::createdAt.desc())
                limit(10)
            }.fetch()

            books.titles() shouldContainExactly listOf("JPA Basics", "Kotlin in Action")
            books.forAll { Hibernate.isInitialized(it.author) shouldBe true }
        }

        test("a nested path inside or uses the left join") {
            queryFactory.selectFrom<Book> {
                leftJoin(Book::author)
                or {
                    Book::author / Author::name eq "lee"
                    Book::status eq DELETED
                }
                orderBy(Book::createdAt.asc())
            }.fetch().titles() shouldContainExactly listOf("Old Book", "Spring 50% off")
        }

        test("returns a plain JPAQuery that more QueryDSL calls can follow") {
            val query = queryFactory.selectFrom<Book> { orderBy(Book::price.desc()) }
                .where(Expressions.TRUE.isTrue)
            query.fetch() shouldHaveSize 4
            query.fetchFirst()?.title shouldBe "Kotlin in Action" // QueryDSL's fetchFirst sets limit 1 on the query
        }

        test("entity named after a JPQL keyword") {
            orderRepository.saveAll(listOf(Order(100), Order(300)))
            queryFactory.selectFrom<Order> { Order::amount gt 200 }.fetch().map { it.amount } shouldContainExactly
                listOf(300)
        }
    }

    context("select") {
        test("projection into a data class") {
            queryFactory.select<Book, BookRow> {
                leftJoin(Book::author)
                select(col(Book::title), Book::author / Author::name)
                Book::price ge 15000
                orderBy(Book::price.asc())
            }.fetch() shouldContainExactly listOf(
                BookRow("JPA Basics", "kim"),
                BookRow("Old Book", null),
                BookRow("Kotlin in Action", "kim"),
            )
        }

        test("single column") {
            queryFactory.select<Book, String> {
                select(col(Book::title))
                Book::status eq ACTIVE
                orderBy(Book::title.asc())
            }.fetch() shouldContainExactly listOf("Kotlin in Action", "Spring 50% off")
        }

        test("group by with aggregates") {
            queryFactory.select<Book, AuthorStat> {
                join(Book::author)
                select(Book::author / Author::name, count(), sum(Book::price))
                groupBy(Book::author / Author::name)
                orderBy((Book::author / Author::name).asc())
            }.fetch() shouldContainExactly listOf(AuthorStat("kim", 2, 45000), AuthorStat("lee", 1, 8000))
        }
    }

    context("selectPage") {
        test("content and count query") {
            val page = queryFactory.selectPage<Book>(PageRequest.of(0, 2)) {
                leftJoin(Book::author, fetch = true)
                Book::status ne DELETED
                orderBy(Book::price.desc())
            }
            page.totalElements shouldBe 3
            page.totalPages shouldBe 2
            page.content.titles() shouldContainExactly listOf("Kotlin in Action", "JPA Basics")
        }

        test("sort from the Pageable, including a nested path") {
            queryFactory.selectPage<Book>(PageRequest.of(0, 10, Sort.by("author.name", "price"))) {
                join(Book::author)
            }.content.titles() shouldContainExactly listOf("JPA Basics", "Kotlin in Action", "Spring 50% off")
        }
    }

    context("join by id (no association)") {
        fun bookId(title: String) = bookRepository.findAll().single { it.title == title }.id!!

        beforeEach {
            reviewRepository.saveAll(
                listOf(
                    Review(bookId("Kotlin in Action"), 5),
                    Review(bookId("Kotlin in Action"), 3),
                    Review(bookId("JPA Basics"), 4),
                ),
            )
        }

        test("inner join with a condition on the joined entity") {
            queryFactory.selectFrom<Book> {
                val review = join(Review::bookId, on = Book::id)
                review(Review::rating) ge 4
                orderBy(Book::price.asc())
            }.fetch().titles() shouldContainExactly listOf("JPA Basics", "Kotlin in Action")
        }

        test("left join keeps books without a match") {
            queryFactory.select<Book, BookRating> {
                val review = leftJoin(Review::bookId, on = Book::id)
                select(col(Book::title), review(Review::rating))
                Book::status ne DELETED
                orderBy(Book::price.asc(), review(Review::rating).asc())
            }.fetch() shouldContainExactly listOf(
                BookRating("Spring 50% off", null),
                BookRating("JPA Basics", 4),
                BookRating("Kotlin in Action", 3),
                BookRating("Kotlin in Action", 5),
            )
        }

        test("group by with an aggregate over the joined entity") {
            queryFactory.select<Book, BookAverage> {
                val review = join(Review::bookId, on = Book::id)
                select(col(Book::title), avg(review(Review::rating)))
                groupBy(Book::title)
                orderBy(Book::title.asc())
            }.fetch() shouldContainExactly listOf(BookAverage("JPA Basics", 4.0), BookAverage("Kotlin in Action", 4.0))
        }

        test("projection page across the join") {
            val page = queryFactory.selectPage<Book, BookRating>(PageRequest.of(0, 2)) {
                val review = join(Review::bookId, on = Book::id)
                select(col(Book::title), review(Review::rating))
                orderBy(review(Review::rating).desc())
            }
            page.totalElements shouldBe 3
            page.content shouldContainExactly listOf(BookRating("Kotlin in Action", 5), BookRating("JPA Basics", 4))
        }

        test("the same entity joined twice gets two aliases") {
            queryFactory.selectFrom<Book> {
                val good = join(Review::bookId, on = Book::id)
                val bad = join(Review::bookId, on = Book::id)
                good(Review::rating) eq 5
                bad(Review::rating) eq 3
            }.fetch().titles() shouldContainExactly listOf("Kotlin in Action")
        }
    }
})
