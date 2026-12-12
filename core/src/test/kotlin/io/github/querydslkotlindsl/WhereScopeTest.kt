package io.github.querydslkotlindsl

import io.github.querydslkotlindsl.Condition.And
import io.github.querydslkotlindsl.Condition.Compare
import io.github.querydslkotlindsl.Condition.In
import io.github.querydslkotlindsl.Condition.Like
import io.github.querydslkotlindsl.Condition.Or
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

class WhereScopeTest : FunSpec({
    class Author(val name: String)
    class Book(val title: String, val price: Int, val author: Author?)

    fun path(vararg names: String) = PropertyPath<Book, Any?>(names.toList())

    test("lines are joined with AND") {
        val spec = where<Book> {
            Book::price gt 1000
            Book::title eq "kotlin"
        }
        spec.condition shouldBe And(
            listOf(Compare(path("price"), Operator.GT, 1000), Compare(path("title"), Operator.EQ, "kotlin")),
        )
    }

    test("a null value skips the condition") {
        val keyword: String? = null
        val min: Int? = null
        val spec = where<Book> {
            Book::title contains keyword
            Book::price ge min
            Book::price.between(null, null)
        }
        spec.condition.shouldBeNull()
    }

    test("between with one open bound") {
        where<Book> { Book::price.between(1000, null) }.condition shouldBe Compare(path("price"), Operator.GE, 1000)
    }

    test("contains escapes LIKE wildcards in the input") {
        where<Book> { Book::title contains "50%_off\\" }.condition shouldBe
            Like(path("title"), "%50\\%\\_off\\\\%", ignoreCase = false)
    }

    test("isIn with an empty list matches nothing, notIn with an empty list is skipped") {
        where<Book> { Book::price isIn emptyList() }.condition shouldBe Condition.AlwaysFalse
        where<Book> { Book::price notIn emptyList() }.condition.shouldBeNull()
        where<Book> { Book::price isIn listOf(1, 2) }.condition shouldBe In(path("price"), listOf(1, 2), negated = false)
    }

    test("or group, empty group skipped, nested path, sort") {
        val spec = where<Book> {
            or {
                Book::title eq "a"
                Book::author / Author::name eq "kim"
            }
            or { Book::title eq null }
            orderBy(Book::price.desc(), (Book::author / Author::name).asc())
        }
        spec.condition shouldBe Or(
            listOf(Compare(path("title"), Operator.EQ, "a"), Compare(path("author", "name"), Operator.EQ, "kim")),
        )
        spec.orders shouldBe listOf(
            SortOrder(path("price"), Direction.DESC),
            SortOrder(path("author", "name"), Direction.ASC),
        )
    }
})
