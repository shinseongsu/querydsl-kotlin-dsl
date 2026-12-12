package io.github.querydslkotlindsl

import io.github.querydslkotlindsl.Condition.And
import io.github.querydslkotlindsl.Condition.Compare
import io.github.querydslkotlindsl.Condition.In
import io.github.querydslkotlindsl.Condition.Like
import io.github.querydslkotlindsl.Condition.Or
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WhereScopeTest {
    class Author(val name: String)
    class Book(val title: String, val price: Int, val author: Author?)

    private fun path(vararg names: String) = PropertyPath<Book, Any?>(names.toList())

    @Test
    fun `lines are joined with AND`() {
        val spec = where<Book> {
            Book::price gt 1000
            Book::title eq "kotlin"
        }
        assertEquals(
            And(listOf(Compare(path("price"), Operator.GT, 1000), Compare(path("title"), Operator.EQ, "kotlin"))),
            spec.condition,
        )
    }

    @Test
    fun `null values skip the condition`() {
        val keyword: String? = null
        val min: Int? = null
        val spec = where<Book> {
            Book::title contains keyword
            Book::price ge min
            Book::price.between(null, null)
        }
        assertNull(spec.condition)
    }

    @Test
    fun `between with one open bound`() {
        val spec = where<Book> { Book::price.between(1000, null) }
        assertEquals(Compare(path("price"), Operator.GE, 1000), spec.condition)
    }

    @Test
    fun `contains escapes wildcards`() {
        val spec = where<Book> { Book::title contains "50%_off\\" }
        assertEquals(Like(path("title"), "%50\\%\\_off\\\\%", ignoreCase = false), spec.condition)
    }

    @Test
    fun `isIn empty matches nothing, notIn empty is skipped`() {
        assertEquals(Condition.AlwaysFalse, where<Book> { Book::price isIn emptyList() }.condition)
        assertNull(where<Book> { Book::price notIn emptyList() }.condition)
        assertEquals(In(path("price"), listOf(1, 2), negated = false), where<Book> { Book::price isIn listOf(1, 2) }.condition)
    }

    @Test
    fun `or group, empty group skipped, nested path, sort`() {
        val spec = where<Book> {
            or {
                Book::title eq "a"
                Book::author / Author::name eq "kim"
            }
            or { Book::title eq null }
            orderBy(Book::price.desc(), (Book::author / Author::name).asc())
        }
        assertEquals(
            Or(listOf(Compare(path("title"), Operator.EQ, "a"), Compare(path("author", "name"), Operator.EQ, "kim"))),
            spec.condition,
        )
        assertEquals(
            listOf(SortOrder(path("price"), Direction.DESC), SortOrder(path("author", "name"), Direction.ASC)),
            spec.orders,
        )
    }
}
