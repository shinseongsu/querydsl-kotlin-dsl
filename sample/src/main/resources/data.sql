insert into author (name) values ('Kim'), ('Lee'), ('Park');

insert into book (title, price, status, published_at, author_id) values
('Kotlin in Action',            32000, 'ON_SALE',      '2024-03-10', 1),
('Effective Kotlin',            28000, 'ON_SALE',      '2025-01-20', 1),
('Kotlin Coroutines Deep Dive', 35000, 'SOLD_OUT',     '2025-06-01', 1),
('Spring Boot in Practice',     30000, 'ON_SALE',      '2023-11-05', 2),
('JPA Programming',             38000, 'ON_SALE',      '2022-08-15', 2),
('Old Java Patterns',           12000, 'DISCONTINUED', '2015-02-01', 2),
('QueryDSL Cookbook',           22000, 'ON_SALE',      '2026-04-01', 3),
('Database Design 101',         18000, 'SOLD_OUT',     '2024-09-30', 3);
