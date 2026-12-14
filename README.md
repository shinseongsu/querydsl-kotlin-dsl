# querydsl-kotlin-dsl

[English](README.md) | [한국어](README-ko.md)

[![CI](https://github.com/shinseongsu/querydsl-kotlin-dsl/actions/workflows/ci.yml/badge.svg)](https://github.com/shinseongsu/querydsl-kotlin-dsl/actions/workflows/ci.yml)

Write QueryDSL queries with a Kotlin DSL. **No Q-classes** (no kapt/KSP setup): queries are built from entity property references, and the result is a plain QueryDSL `JPAQuery`, so it mixes freely with your existing QueryDSL code.

```kotlin
queryFactory.selectFrom<Book> {
    leftJoin(Book::author, fetch = true)
    Book::price gt 10000
    Book::status eq status                  // skipped when null
    Book::author / Author::name eq "kim"    // uses the LEFT JOIN above
    orderBy(Book::createdAt.desc())
    limit(20)
}.fetch()
```

## Installation

```kotlin
// Spring Boot 3+ (jakarta)
implementation("io.github.shinseongsu:querydsl-kotlin-dsl:<version>")
// Spring Boot 2 (javax)
implementation("io.github.shinseongsu:querydsl-kotlin-dsl-javax:<version>")
```

QueryDSL and Spring Data are not pulled in. Your project's versions are used.

## Modules

Add the one module that matches your stack: Spring Boot 3+ (jakarta) or Spring Boot 2 (javax).

| Module | Spring Boot 3+ (jakarta) | Spring Boot 2 (javax) |
|---|---|---|
| QueryDSL DSL (**main**) | `querydsl-kotlin-dsl` | `querydsl-kotlin-dsl-javax` |
| Spring Data `Specification` (secondary, no QueryDSL) | `querydsl-kotlin-dsl-jpa` | `querydsl-kotlin-dsl-jpa-javax` |

- `core`: store-independent syntax and condition tree. Pulled in by the modules above.
- `sample`: a bookstore Spring Boot app with a DDD layout. See [sample/README.md](sample/README.md).

| | jakarta modules | javax modules |
|---|---|---|
| Tested with | Spring Boot 3.5, Hibernate 6.6, QueryDSL OpenFeign 7.8 | Spring Boot 2.7, Hibernate 5.6, QueryDSL 5.1 |
| QueryDSL dependency | `io.github.openfeign.querydsl:querydsl-jpa` | `com.querydsl:querydsl-jpa` |
| Minimum Java | 17 | 8 |

The javax modules are not separate code. They are the jakarta sources with `jakarta.persistence` → `javax.persistence` swapped and recompiled against Spring Boot 2 ([gradle/javax-copy.gradle.kts](gradle/javax-copy.gradle.kts)). The same tests run against both.

The library is built with Kotlin 2.2. Use a Kotlin 2.x plugin even on Spring Boot 2 projects.

## Queries (`JPAQueryFactory`)

```kotlin
// Entity -> JPAQuery<Book>
queryFactory.selectFrom<Book> { ... }.fetch()

// Projection -> JPAQuery<BookRow>  (mapped to a constructor with as many parameters as columns)
data class BookRow(val title: String, val authorName: String?)
queryFactory.select<Book, BookRow> {
    leftJoin(Book::author)
    select(col(Book::title), Book::author / Author::name)
    Book::price ge 15000
}.fetch()

// Single column -> JPAQuery<String>
queryFactory.select<Book, String> { select(col(Book::title)) }.fetch()

// group by + aggregates
data class AuthorStat(val name: String, val count: Long, val total: Long)
queryFactory.select<Book, AuthorStat> {
    join(Book::author)
    select(Book::author / Author::name, count(), sum(Book::price))
    groupBy(Book::author / Author::name)
}.fetch()

// ID join (aggregates that reference each other by ID, with no association)
queryFactory.select<Book, BookRow> {
    val author = join(Author::id, on = Book::authorId)
    select(col(Book::title), author(Author::name))
    author(Author::name) eq "Kim"
}.fetch()

// Page: content query + count query (same joins and conditions, without fetch joins and ordering).
// For projections use selectPage<Book, BookRow>
val page: Page<Book> = queryFactory.selectPage<Book>(pageable) {
    leftJoin(Book::author, fetch = true)
    Book::status ne DELETED
    orderBy(Book::price.desc())     // used only when the pageable has no sort
}
```

- Association joins: `join` / `leftJoin(Book::author, fetch = true)`. Conditions, ordering and selects on a joined path use that join's alias.
- ID join (no association): `val author = join(Author::id, on = Book::authorId)` → `inner join Author author on author.id = book.authorId`. Then use `author(Author::name)`. Meant for DDD layouts where aggregates reference each other only by ID. `leftJoin` works too, and joining the same entity twice gives each join its own alias. Mismatched property types, or passing another entity's property to `author(...)`, fail to compile.
- Aggregates: `count()`, `count(prop)`, `countDistinct`, `sum`, `avg`, `min`, `max`. Result types follow JPQL (`count` and integer `sum` are `Long`, `avg` is `Double`).
- `offset(n)`, `limit(n)`.
- The return value is just a `JPAQuery`, so you can keep chaining QueryDSL calls such as `.where(...)`, `.fetchOne()`, `.fetchFirst()`. The root alias matches the default Q-class variable name (`book`), so it mixes with Q-classes if you have them. Entities named after JPQL reserved words (`Order`) become `order1`.

### Mixing with existing QueryDSL code (projects with Q-classes)

```kotlin
queryFactory.selectFrom(book)
    .leftJoin(book.author).fetchJoin()
    .filter(book) { Book::price gt 10000; orderBy(Book::createdAt.desc()) }
    .fetch()

queryFactory.selectFrom(book)
    .where(book.author.id.eq(authorId), book.predicate { Book::title contains keyword })
    .fetch()
```

### Repository (`QuerydslPredicateExecutor`)

```kotlin
interface BookRepository : JpaRepository<Book, Long>, QuerydslPredicateExecutor<Book>

bookRepository.findAll { Book::price gt 10000; orderBy(Book::createdAt.desc()) }
bookRepository.findAll(PageRequest.of(0, 20)) { ... }
bookRepository.findOne { ... } / findFirst { ... } / count { ... } / exists { ... }
```

The repository style cannot specify joins, so association paths become implicit INNER JOINs (QueryDSL's default). For queries that use a nullable association inside `or`, use `selectFrom<Book> { leftJoin(...) }` instead.

## Syntax

```kotlin
queryFactory.selectFrom<Book> {
    Book::title contains keyword            // skipped when keyword is null
    Book::status eq status                  // likewise skipped when null
    Book::price.between(minPrice, maxPrice) // open range when one side is null
    Book::author / Author::name eq "kim"    // associated entity or Embedded path
    Book::status isIn statuses              // empty list -> no results
    Book::deletedAt.isNull()
    or {
        Book::status eq ACTIVE
        Book::status eq PENDING
    }
    not { Book::title startsWith "[draft]" }
    orderBy(Book::createdAt.desc(), Book::id.asc())
}
```

- Conditions on separate lines are combined with AND. Group them with `or { }`, `and { }`, `not { }`.
- **A null value skips the condition.** Search filters need no `if` or `BooleanBuilder`. To compare with null, use `isNull()` / `isNotNull()`.
- `isIn(emptyList())` means "no results", not "everything", so an empty filter never leaks the whole table. `notIn(emptyList())` is skipped.
- `contains` / `startsWith` / `endsWith` match `%` and `_` in the input literally (escaped). Use `like` for your own wildcards.
- Operators: `eq` `ne` `gt` `ge` `lt` `le` `between` `like` `contains` `containsIgnoreCase` `startsWith` `endsWith` `isIn` `notIn` `isNull` `isNotNull`
- **Type mismatches fail to compile.** `Book::price eq "x"`, `Book::price contains "x"`, and properties of another entity (`Other::x eq 1`) do not compile.

## Secondary: JPA Specification (`jpa` module)

The same condition syntax as a Spring Data `Specification`, without QueryDSL.

```kotlin
interface BookRepository : JpaRepository<Book, Long>, JpaSpecificationExecutor<Book>

bookRepository.findAll { ... }                         // List<Book>
bookRepository.findAll(PageRequest.of(0, 20)) { ... }  // Page<Book>
bookRepository.findOne { ... }                         // Book?  (throws on 2+ rows)
bookRepository.findFirst { ...; orderBy(...) }         // Book?
bookRepository.count { ... }
bookRepository.exists { ... }

// Convert directly
val spec = where<Book> { ... }
spec.toSpecification()
spec.toSort()
```

- Paging uses the `Pageable`'s sort if it has one, otherwise the block's `orderBy`.
- Association paths (`Book::author / Author::name`) become **LEFT JOIN**s, so `or { author.name eq x; status eq y }` keeps rows without an author. The same path shares one JOIN.

## Not yet supported

- Joins and conditions on collection associations (`OneToMany`), subqueries, having, ordering by aggregates
- Function comparisons (only `containsIgnoreCase`, not `lower(x) = ...`)
- MongoDB and Elasticsearch modules (planned, translating the same core condition tree)

## Known limitations

Type checking relies on `kotlin.internal.OnlyInputTypes`, an internal annotation of the Kotlin standard library (the same one `listOf(...).contains` uses). Without it, `KProperty1` covariance would infer `Any` and let `Book::price eq "x"` compile. Verified on Kotlin 2.2; check again when upgrading Kotlin.

## Build

```
./gradlew build
```

Tests are written with [Kotest](https://kotest.io) and run on H2 against both the jakarta and javax modules.
