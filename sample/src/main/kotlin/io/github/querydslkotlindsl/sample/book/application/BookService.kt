package io.github.querydslkotlindsl.sample.book.application

import io.github.querydslkotlindsl.sample.author.domain.AuthorRepository
import io.github.querydslkotlindsl.sample.book.domain.Book
import io.github.querydslkotlindsl.sample.book.domain.BookRepository
import io.github.querydslkotlindsl.sample.common.NotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate

data class RegisterBook(val title: String, val price: Int, val authorId: Long, val publishedAt: LocalDate)

/** Write-side use cases. They load the aggregate, call its methods and save it. */
@Service
@Transactional
class BookService(
    private val bookRepository: BookRepository,
    private val authorRepository: AuthorRepository,
) {
    fun register(command: RegisterBook): Long {
        if (!authorRepository.existsById(command.authorId)) throw NotFoundException("author ${command.authorId}")
        val book = Book.register(command.title, command.price, command.authorId, command.publishedAt)
        return bookRepository.save(book).id!!
    }

    fun changePrice(bookId: Long, price: Int) = book(bookId).changePrice(price)

    fun soldOut(bookId: Long) = book(bookId).soldOut()

    fun restock(bookId: Long) = book(bookId).restock()

    fun discontinue(bookId: Long) = book(bookId).discontinue()

    private fun book(id: Long) = bookRepository.findById(id) ?: throw NotFoundException("book $id")
}
