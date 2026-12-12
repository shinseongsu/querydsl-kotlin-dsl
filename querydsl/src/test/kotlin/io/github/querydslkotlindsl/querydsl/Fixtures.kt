package io.github.querydslkotlindsl.querydsl

import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.Id
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.querydsl.QuerydslPredicateExecutor
import com.querydsl.jpa.impl.JPAQueryFactory
import jakarta.persistence.EntityManager
import org.springframework.context.annotation.Bean
import java.time.LocalDate

@SpringBootApplication
open class TestApplication {
    @Bean open fun jpaQueryFactory(em: EntityManager) = JPAQueryFactory(em)
}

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

@Entity
@Table(name = "orders")
class Order(
    val amount: Int,
    @Id @GeneratedValue val id: Long? = null,
)

/** References a book by id only (no association), like an aggregate in another bounded context. */
@Entity
class Review(
    val bookId: Long,
    val rating: Int,
    @Id @GeneratedValue val id: Long? = null,
)

interface OrderRepository : JpaRepository<Order, Long>
interface ReviewRepository : JpaRepository<Review, Long>
interface AuthorRepository : JpaRepository<Author, Long>
interface BookRepository : JpaRepository<Book, Long>, QuerydslPredicateExecutor<Book>
