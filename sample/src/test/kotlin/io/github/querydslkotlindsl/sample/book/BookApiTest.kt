package io.github.querydslkotlindsl.sample.book

import io.kotest.core.spec.style.FunSpec
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import org.springframework.transaction.annotation.Transactional

/** Runs against data.sql. Each test is rolled back, so commands don't leak into other tests. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BookApiTest(mockMvc: MockMvc) : FunSpec({

    context("GET /books") {
        test("no conditions: every book, newest first") {
            mockMvc.get("/books?size=3").andExpect {
                status { isOk() }
                jsonPath("$.page.totalElements") { value(8) }
                jsonPath("$.content.length()") { value(3) }
                jsonPath("$.content[0].title") { value("QueryDSL Cookbook") }
                jsonPath("$.content[0].authorName") { value("Park") }
            }
        }

        test("keyword + status") {
            mockMvc.get("/books?keyword=KOTLIN&status=ON_SALE").andExpect {
                jsonPath("$.page.totalElements") { value(2) }
                jsonPath("$.content[0].title") { value("Effective Kotlin") }
                jsonPath("$.content[1].title") { value("Kotlin in Action") }
            }
        }

        test("author name (a joined aggregate) + price range") {
            mockMvc.get("/books?authorName=Lee&minPrice=20000&maxPrice=35000").andExpect {
                jsonPath("$.page.totalElements") { value(1) }
                jsonPath("$.content[0].title") { value("Spring Boot in Practice") }
            }
        }

        test("published date") {
            mockMvc.get("/books?publishedFrom=2025-01-01").andExpect {
                jsonPath("$.page.totalElements") { value(3) }
            }
        }
    }

    test("GET /books/new") {
        mockMvc.get("/books/new?limit=2").andExpect {
            jsonPath("$.length()") { value(2) }
            jsonPath("$[0].title") { value("QueryDSL Cookbook") }
            jsonPath("$[1].title") { value("Effective Kotlin") }
        }
    }

    test("GET /books/stats/authors") {
        mockMvc.get("/books/stats/authors").andExpect {
            jsonPath("$.length()") { value(3) }
            jsonPath("$[0].authorName") { value("Kim") }
            jsonPath("$[0].bookCount") { value(3) }
            jsonPath("$[0].latestPublishedAt") { value("2025-06-01") }
            jsonPath("$[1].authorName") { value("Lee") }
            jsonPath("$[1].bookCount") { value(2) } // the discontinued book is excluded
            jsonPath("$[1].averagePrice") { value(34000.0) }
        }
    }

    context("commands") {
        test("register a book, then find it") {
            mockMvc.post("/books") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"title":"New Kotlin Book","price":25000,"authorId":3,"publishedAt":"2026-12-01"}"""
            }.andExpect {
                status { isCreated() }
                jsonPath("$.id") { isNumber() }
            }
            mockMvc.get("/books?keyword=new kotlin").andExpect {
                jsonPath("$.content[0].authorName") { value("Park") }
                jsonPath("$.content[0].status") { value("ON_SALE") }
            }
        }

        test("register with an unknown author -> 404") {
            mockMvc.post("/books") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"title":"x","price":1000,"authorId":999,"publishedAt":"2026-12-01"}"""
            }.andExpect { status { isNotFound() } }
        }

        test("change price, and a non-positive price -> 400") {
            mockMvc.patch("/books/1/price") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"price":29000}"""
            }.andExpect { status { isOk() } }
            mockMvc.get("/books?keyword=kotlin in action").andExpect { jsonPath("$.content[0].price") { value(29000) } }

            mockMvc.patch("/books/1/price") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"price":0}"""
            }.andExpect { status { isBadRequest() } }
        }

        test("a discontinued book cannot be changed -> 409") {
            mockMvc.post("/books/1/discontinue").andExpect { status { isOk() } }
            mockMvc.patch("/books/1/price") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"price":1000}"""
            }.andExpect { status { isConflict() } }
        }

        test("sold out then restock") {
            mockMvc.post("/books/1/sold-out").andExpect { status { isOk() } }
            mockMvc.get("/books?keyword=kotlin in action").andExpect { jsonPath("$.content[0].status") { value("SOLD_OUT") } }
            mockMvc.post("/books/1/restock").andExpect { status { isOk() } }
            mockMvc.post("/books/1/restock").andExpect { status { isConflict() } }
        }
    }
})
