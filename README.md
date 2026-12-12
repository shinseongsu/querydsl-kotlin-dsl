# querydsl-kotlin-dsl

QueryDSL을 Kotlin DSL로 씁니다. **Q 클래스 없이**(kapt/KSP 설정 없이) 엔티티 프로퍼티 참조로 쿼리를 만들고, 결과는 그대로 QueryDSL `JPAQuery`라서 기존 QueryDSL 코드와 섞어 쓸 수 있습니다.

```kotlin
queryFactory.selectFrom<Book> {
    leftJoin(Book::author, fetch = true)
    Book::price gt 10000
    Book::status eq status                  // null이면 조건 생략
    Book::author / Author::name eq "kim"    // 위 LEFT JOIN을 사용
    orderBy(Book::createdAt.desc())
    limit(20)
}.fetch()
```

## 모듈

| 모듈 | 내용 |
|---|---|
| `core` | 저장소와 무관한 문법과 조건 트리 |
| `querydsl` | **본체.** `JPAQueryFactory` DSL, 기존 QueryDSL 쿼리에 섞어 쓰기, `QuerydslPredicateExecutor` Repository 확장 |
| `jpa` | 보조. QueryDSL 없이 Spring Data `Specification`으로 같은 조건 문법을 쓰는 Repository 확장 |

빌드·테스트 기준은 Spring Boot 3.5(Spring Data JPA 3.5, Hibernate 6.6), QueryDSL OpenFeign 7.8, Kotlin 2.2, Java 17입니다.

## 쿼리 (`JPAQueryFactory`)

```kotlin
// 엔티티 조회 -> JPAQuery<Book>
queryFactory.selectFrom<Book> { ... }.fetch()

// 프로젝션 -> JPAQuery<BookRow>  (컬럼 수와 같은 파라미터 수의 생성자로 매핑)
data class BookRow(val title: String, val authorName: String?)
queryFactory.select<Book, BookRow> {
    leftJoin(Book::author)
    select(col(Book::title), Book::author / Author::name)
    Book::price ge 15000
}.fetch()

// 단일 컬럼 -> JPAQuery<String>
queryFactory.select<Book, String> { select(col(Book::title)) }.fetch()

// group by + 집계
data class AuthorStat(val name: String, val count: Long, val total: Long)
queryFactory.select<Book, AuthorStat> {
    join(Book::author)
    select(Book::author / Author::name, count(), sum(Book::price))
    groupBy(Book::author / Author::name)
}.fetch()

// 페이지: 내용 쿼리 + count 쿼리(같은 join·조건, fetch join·정렬 제외)
val page: Page<Book> = queryFactory.selectPage<Book>(pageable) {
    leftJoin(Book::author, fetch = true)
    Book::status ne DELETED
    orderBy(Book::price.desc())     // pageable에 정렬이 없을 때만 사용
}
```

- join: `join` / `leftJoin(Book::author, fetch = true)`. join한 경로의 조건·정렬·select는 그 join alias를 씁니다.
- 집계: `count()`, `count(prop)`, `countDistinct`, `sum`, `avg`, `min`, `max`. 결과 타입은 JPQL을 따릅니다(count·정수 sum은 `Long`, avg는 `Double`).
- `offset(n)`, `limit(n)`.
- 반환값이 그냥 `JPAQuery`라 `.where(...)`, `.fetchOne()`, `.fetchFirst()` 등 QueryDSL 호출을 이어서 할 수 있습니다. 루트 alias가 Q 클래스 기본 변수명(`book`)과 같아서 Q 클래스가 있으면 섞어도 됩니다. JPQL 예약어와 겹치는 엔티티(`Order`)는 `order1`이 됩니다.

### 기존 QueryDSL 코드에 섞어 쓰기 (Q 클래스 있는 프로젝트)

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

Repository 방식은 join을 지정할 수 없어서 연관 경로가 암묵적 INNER JOIN이 됩니다(QueryDSL 기본 동작). `or` 안에서 nullable 연관을 쓰는 쿼리는 `selectFrom<Book> { leftJoin(...) }`으로 쓰세요.

## 문법

```kotlin
queryFactory.selectFrom<Book> {
    Book::title contains keyword            // keyword가 null이면 조건 생략
    Book::status eq status                  // 마찬가지로 null이면 생략
    Book::price.between(minPrice, maxPrice) // 한쪽만 null이면 열린 구간
    Book::author / Author::name eq "kim"    // 연관 엔티티, Embedded 경로
    Book::status isIn statuses              // 빈 리스트면 결과 없음
    Book::deletedAt.isNull()
    or {
        Book::status eq ACTIVE
        Book::status eq PENDING
    }
    not { Book::title startsWith "[draft]" }
    orderBy(Book::createdAt.desc(), Book::id.asc())
}
```

- 줄마다 쓴 조건은 AND로 묶입니다. `or { }`, `and { }`, `not { }`으로 묶음을 만듭니다.
- **null 값은 조건을 생략합니다.** 검색 필터에 `if`/`BooleanBuilder`가 필요 없습니다. null과 비교하려면 `isNull()` / `isNotNull()`을 씁니다.
- `isIn(emptyList())`는 "전체 조회"가 아니라 "결과 없음"입니다. 필터가 비었다고 전체 데이터가 나가는 사고를 막기 위해서입니다. `notIn(emptyList())`는 생략됩니다.
- `contains` / `startsWith` / `endsWith`는 입력의 `%`, `_`를 문자 그대로 검색합니다(escape 처리). 와일드카드를 직접 쓰려면 `like`를 씁니다.
- 연산자: `eq` `ne` `gt` `ge` `lt` `le` `between` `like` `contains` `containsIgnoreCase` `startsWith` `endsWith` `isIn` `notIn` `isNull` `isNotNull`
- **타입이 맞지 않으면 컴파일 에러입니다.** `Book::price eq "x"`, `Book::price contains "x"`, 다른 엔티티의 프로퍼티(`Other::x eq 1`)는 컴파일되지 않습니다.

## 보조: JPA Specification (`jpa` 모듈)

QueryDSL 없이 같은 조건 문법을 Spring Data `Specification`으로 씁니다.

```kotlin
interface BookRepository : JpaRepository<Book, Long>, JpaSpecificationExecutor<Book>

bookRepository.findAll { ... }                         // List<Book>
bookRepository.findAll(PageRequest.of(0, 20)) { ... }  // Page<Book>
bookRepository.findOne { ... }                         // Book?  (2건 이상이면 예외)
bookRepository.findFirst { ...; orderBy(...) }         // Book?
bookRepository.count { ... }
bookRepository.exists { ... }

// 직접 변환
val spec = where<Book> { ... }
spec.toSpecification()
spec.toSort()
```

- 페이징 정렬은 `Pageable`에 정렬이 있으면 그것을, 없으면 블록의 `orderBy`를 씁니다.
- 연관 엔티티 경로(`Book::author / Author::name`)는 **LEFT JOIN**으로 변환합니다. `or { author.name eq x; status eq y }`에서 author가 없는 행이 빠지지 않습니다. 같은 경로는 JOIN 하나를 같이 씁니다.

## 아직 안 하는 것

- 컬렉션 연관(`OneToMany`) join·조건, 서브쿼리, having, 집계 기준 정렬
- 함수 비교(`lower(x) = ...` 외 `containsIgnoreCase`만 지원)
- MongoDB, Elasticsearch 모듈 (core 조건 트리를 그대로 변환하는 구조로 추가 예정)

## 알려진 제약

타입 검사는 Kotlin 표준 라이브러리 내부 애너테이션 `kotlin.internal.OnlyInputTypes`를 씁니다(`listOf(...).contains`가 쓰는 것과 같음). 이게 없으면 `KProperty1`의 공변성 때문에 `Book::price eq "x"`가 `Any`로 추론되어 컴파일됩니다. Kotlin 2.2에서 동작을 확인했고, 버전을 올릴 때 확인이 필요합니다.

## 빌드

```
./gradlew build
```
