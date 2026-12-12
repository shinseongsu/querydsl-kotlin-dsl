package io.github.querydslkotlindsl.sample.author.domain

interface AuthorRepository {
    fun existsById(id: Long): Boolean
}
