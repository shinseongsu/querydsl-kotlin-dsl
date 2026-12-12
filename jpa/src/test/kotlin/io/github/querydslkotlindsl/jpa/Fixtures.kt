package io.github.querydslkotlindsl.jpa

import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.Id
import jakarta.persistence.ManyToOne
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import java.time.LocalDate

@SpringBootApplication
open class TestApplication

enum class Status { ACTIVE, PENDING, DELETED }

@Entity
class Author(
    val name: String,
    @Id @GeneratedValue val id: Long? = null,
)

@Entity
class Book(
    val title: String,
    val price: Int,
    @Enumerated(EnumType.STRING) val status: Status,
    val createdAt: LocalDate,
    @ManyToOne(fetch = FetchType.LAZY) val author: Author? = null,
    @Id @GeneratedValue val id: Long? = null,
)

interface AuthorRepository : JpaRepository<Author, Long>
interface BookRepository : JpaRepository<Book, Long>, JpaSpecificationExecutor<Book>
