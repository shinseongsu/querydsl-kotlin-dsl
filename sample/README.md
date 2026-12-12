# sample: bookstore

`querydsl-kotlin-dsl`을 DDD 구조의 Spring Boot 앱에 넣은 예제입니다. 쓰기는 도메인 모델(애그리거트)을 거치고, 조회는 이 라이브러리로 DB에서 읽기 모델(DTO)을 바로 뽑습니다.

## 구조

```
sample/
├── author/
│   ├── domain/            Author (애그리거트 루트), AuthorRepository (포트)
│   └── infrastructure/    JpaAuthorRepository (Spring Data 어댑터)
├── book/
│   ├── domain/            Book (애그리거트 루트, 규칙은 여기), BookStatus, BookRepository (포트)
│   ├── application/       BookService (쓰기 유스케이스)
│   │   └── query/         BookQueries (읽기 포트), BookSummary · AuthorSales (읽기 모델)
│   ├── infrastructure/    JpaBookRepository (쓰기 어댑터), QuerydslBookQueries (읽기 어댑터 ← 이 라이브러리)
│   └── presentation/      BookController
└── common/                ErrorHandler
```

- **애그리거트는 서로 ID로만 참조합니다.** `Book`은 `Author` 객체가 아니라 `authorId`만 갖습니다.
- **쓰기**: Controller → `BookService` → `Book`의 메서드(`changePrice`, `soldOut`, `discontinue` …) → `BookRepository`. 가격은 항상 양수, 단종된 책은 변경 불가 같은 규칙은 `Book` 안에 있습니다.
- **읽기**: Controller → `BookQueries` → `QuerydslBookQueries`. 도메인 모델을 거치지 않고 화면에 필요한 모양으로 바로 조회합니다. 애그리거트를 넘는 조회(책 + 저자 이름)는 ID join으로 합니다.

## 실행

```
./gradlew :sample:bootRun
```

H2 메모리 DB에 `data.sql`의 저자 3명, 책 8권이 들어갑니다.

| 요청 | 내용 |
|---|---|
| `GET /books` | 책 검색 + 페이지. 조건은 모두 선택 사항 |
| `GET /books/new?limit=3` | 판매 중인 신간 |
| `GET /books/stats/authors` | 저자별 책 수, 평균 가격, 최근 출간일 |
| `POST /books` | 책 등록 (`{"title","price","authorId","publishedAt"}`) |
| `PATCH /books/{id}/price` | 가격 변경 (`{"price"}`) |
| `POST /books/{id}/sold-out` · `/restock` · `/discontinue` | 상태 변경 |

규칙 위반은 400(잘못된 값), 409(지금 상태에서 불가), 없는 대상은 404입니다.

```
curl 'localhost:8080/books?keyword=kotlin&status=ON_SALE'
curl 'localhost:8080/books?authorName=Lee&minPrice=20000&maxPrice=35000'
curl 'localhost:8080/books/stats/authors'
curl -X PATCH localhost:8080/books/1/price -H 'Content-Type: application/json' -d '{"price":29000}'
```

## 읽기 쪽 쿼리

[`QuerydslBookQueries`](src/main/kotlin/io/github/querydslkotlindsl/sample/book/infrastructure/QuerydslBookQueries.kt)

```kotlin
override fun search(condition: BookSearchCondition, pageable: Pageable): Page<BookSummary> =
    queryFactory.selectPage<Book, BookSummary>(pageable) {
        val author = join(Author::id, on = Book::authorId)      // 연관관계 없이 ID로 join
        select(
            col(Book::id), col(Book::title), author(Author::name),
            col(Book::price), col(Book::status), col(Book::publishedAt),
        )
        Book::title containsIgnoreCase condition.keyword        // null이면 생략
        author(Author::name) eq condition.authorName
        Book::status eq condition.status
        Book::price.between(condition.minPrice, condition.maxPrice)
        Book::publishedAt ge condition.publishedFrom
        orderBy(Book::publishedAt.desc(), Book::id.desc())
    }
```

검색 조건이 6개지만 `if`가 없습니다. `author(...)`에는 `Author`의 프로퍼티만 넣을 수 있고, `join(Author::id, on = Book::authorId)`의 두 프로퍼티 타입이 다르면 컴파일되지 않습니다.

## 테스트

- `BookTest`: `Book` 애그리거트 규칙 단위 테스트 (Spring 없이)
- `BookApiTest`: 조회·명령 API 전체 (테스트마다 롤백)
