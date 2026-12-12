package io.github.querydslkotlindsl.sample.book.presentation

import io.github.querydslkotlindsl.sample.book.application.BookService
import io.github.querydslkotlindsl.sample.book.application.RegisterBook
import io.github.querydslkotlindsl.sample.book.application.query.AuthorSales
import io.github.querydslkotlindsl.sample.book.application.query.BookQueries
import io.github.querydslkotlindsl.sample.book.application.query.BookSearchCondition
import io.github.querydslkotlindsl.sample.book.application.query.BookSummary
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

data class ChangePriceRequest(val price: Int)
data class RegisteredBook(val id: Long)

@RestController
@RequestMapping("/books")
class BookController(
    private val bookService: BookService,
    private val bookQueries: BookQueries,
) {
    // ---- queries ----

    /** GET /books?keyword=kotlin&status=ON_SALE&minPrice=20000&page=0&size=10 */
    @GetMapping
    fun search(condition: BookSearchCondition, @PageableDefault(size = 10) pageable: Pageable): Page<BookSummary> =
        bookQueries.search(condition, pageable)

    /** GET /books/new?limit=3 */
    @GetMapping("/new")
    fun newArrivals(@RequestParam(defaultValue = "5") limit: Long): List<BookSummary> = bookQueries.newArrivals(limit)

    /** GET /books/stats/authors */
    @GetMapping("/stats/authors")
    fun authorSales(): List<AuthorSales> = bookQueries.authorSales()

    // ---- commands ----

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun register(@RequestBody command: RegisterBook) = RegisteredBook(bookService.register(command))

    @PatchMapping("/{id}/price")
    fun changePrice(@PathVariable id: Long, @RequestBody request: ChangePriceRequest) = bookService.changePrice(id, request.price)

    @PostMapping("/{id}/sold-out")
    fun soldOut(@PathVariable id: Long) = bookService.soldOut(id)

    @PostMapping("/{id}/restock")
    fun restock(@PathVariable id: Long) = bookService.restock(id)

    @PostMapping("/{id}/discontinue")
    fun discontinue(@PathVariable id: Long) = bookService.discontinue(id)
}
