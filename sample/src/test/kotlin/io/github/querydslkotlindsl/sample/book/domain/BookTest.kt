package io.github.querydslkotlindsl.sample.book.domain

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate

/** The aggregate's rules, without Spring or a database. */
class BookTest : FunSpec({
    fun newBook() = Book.register("Kotlin in Action", 32000, authorId = 1, publishedAt = LocalDate.of(2024, 3, 10))

    test("a new book is on sale") {
        newBook().status shouldBe BookStatus.ON_SALE
    }

    test("register rejects a blank title or a non-positive price") {
        shouldThrow<IllegalArgumentException> { Book.register(" ", 1000, 1, LocalDate.now()) }
        shouldThrow<IllegalArgumentException> { Book.register("title", 0, 1, LocalDate.now()) }
    }

    test("change price") {
        val book = newBook()
        book.changePrice(30000)
        book.price shouldBe 30000
        shouldThrow<IllegalArgumentException> { book.changePrice(-1) }
    }

    test("sold out and restock") {
        val book = newBook()
        book.soldOut()
        book.status shouldBe BookStatus.SOLD_OUT
        shouldThrow<IllegalStateException> { book.soldOut() }
        book.restock()
        book.status shouldBe BookStatus.ON_SALE
        shouldThrow<IllegalStateException> { book.restock() }
    }

    test("a discontinued book cannot change") {
        val book = newBook()
        book.discontinue()
        book.status shouldBe BookStatus.DISCONTINUED
        shouldThrow<IllegalStateException> { book.changePrice(1000) }
        shouldThrow<IllegalStateException> { book.discontinue() }
        shouldThrow<IllegalStateException> { book.restock() }
    }
})
