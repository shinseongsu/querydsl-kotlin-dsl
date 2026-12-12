package io.github.querydslkotlindsl.sample.book.domain

import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import java.time.LocalDate

/**
 * Aggregate root. State changes only through its methods, which keep the rules:
 * - the price is always positive
 * - a discontinued book cannot be changed any more
 * - only a book on sale can sell out, and only a sold-out book can be restocked
 *
 * The author is another aggregate, referenced by [authorId] only.
 */
@Entity
class Book private constructor(
    title: String,
    price: Int,
    val authorId: Long,
    val publishedAt: LocalDate,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null

    var title: String = title
        private set

    var price: Int = price
        private set

    @Enumerated(EnumType.STRING)
    var status: BookStatus = BookStatus.ON_SALE
        private set

    fun changePrice(newPrice: Int) {
        checkNotDiscontinued()
        require(newPrice > 0) { "price must be positive: $newPrice" }
        price = newPrice
    }

    fun soldOut() {
        check(status == BookStatus.ON_SALE) { "only a book on sale can sell out (now $status)" }
        status = BookStatus.SOLD_OUT
    }

    fun restock() {
        check(status == BookStatus.SOLD_OUT) { "only a sold-out book can be restocked (now $status)" }
        status = BookStatus.ON_SALE
    }

    fun discontinue() {
        checkNotDiscontinued()
        status = BookStatus.DISCONTINUED
    }

    private fun checkNotDiscontinued() = check(status != BookStatus.DISCONTINUED) { "book $id is discontinued" }

    companion object {
        fun register(title: String, price: Int, authorId: Long, publishedAt: LocalDate): Book {
            require(title.isNotBlank()) { "title is blank" }
            require(price > 0) { "price must be positive: $price" }
            return Book(title, price, authorId, publishedAt)
        }
    }
}
