package io.github.querydslkotlindsl.sample.author.infrastructure

import io.github.querydslkotlindsl.sample.author.domain.Author
import io.github.querydslkotlindsl.sample.author.domain.AuthorRepository
import org.springframework.data.repository.Repository

interface JpaAuthorRepository : Repository<Author, Long>, AuthorRepository
