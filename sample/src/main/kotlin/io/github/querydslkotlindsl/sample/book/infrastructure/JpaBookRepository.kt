package io.github.querydslkotlindsl.sample.book.infrastructure

import io.github.querydslkotlindsl.sample.book.domain.Book
import io.github.querydslkotlindsl.sample.book.domain.BookRepository
import org.springframework.data.repository.Repository

interface JpaBookRepository : Repository<Book, Long>, BookRepository
