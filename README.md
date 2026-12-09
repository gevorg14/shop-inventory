# Stockroom

Small shop inventory app. Java 21, Spring Boot, PostgreSQL, Thymeleaf.

Products, receipts, sales, returns, write-offs, stock counts, CSV import/export and two account roles. One store, one warehouse, prices in EUR.

Local demo (H2 database). Set `DEMO_PASSWORD` to your own password of at least 10 characters, then run:

```sh
mvn spring-boot:run -Dspring-boot.run.profiles=demo
```

Open http://localhost:8081. Sign in with `admin` or `staff` and your chosen password. Demo data stays in `data/`. The password is used when accounts are first created.

For PostgreSQL, set `DB_PASSWORD` and `ADMIN_PASSWORD` (at least 10 characters), run `docker compose up -d`, then `mvn spring-boot:run`. Set `ADMIN_USERNAME` if needed. The first admin is created only when the user table is empty.

Run checks with `mvn test`. Stock counts take the actual counted quantity. Archived products keep their history. CSV import adds new products with zero stock.
