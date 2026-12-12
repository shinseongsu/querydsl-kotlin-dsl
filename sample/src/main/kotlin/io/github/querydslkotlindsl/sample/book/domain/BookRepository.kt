package io.github.querydslkotlindsl.sample.book.domain

interface BookRepository {
    fun save(book: Book): Book
    fun findById(id: Long): Book?
}
