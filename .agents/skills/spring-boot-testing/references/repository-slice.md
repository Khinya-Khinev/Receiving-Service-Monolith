# Repository slice tests (@PostgresDataJpaTest)

## Class skeleton

```java
@ActiveProfiles("test")
@PostgresDataJpaTest
class PaymentCardRepositoryTest {

    @Autowired private PaymentCardRepository cardRepository;
    @Autowired private UserRepository userRepository;
    //...
}
```

Package: `...infrastructure.repository_postgres`. Autowire the repository under
test plus any repository needed to persist the parent entity.

## Naming

`method_condition_expectedResult`, e.g. `findByIdWithLock_missingUser_returnsEmpty`,
`countCardsOfUser_countsDeactivatedCardsToo`. Skip the condition when there is
only one scenario.

## Rules

- Create data only with fixtures: `UserFixtures.uniqueUser()`,
  `CardFixtures.uniqueCard(owner)`. Always use the `unique*` variants, because
  business keys (email, card number) have unique constraints. See `fixtures.md`.
- Persist with `saveAndFlush(...)`, never `save(...)`, so the SQL actually
  runs and constraints/queries are exercised.
- Persist the parent first (user), then the children (cards) that reference it.
- Test only methods that you wrote: custom `@Query`, derived queries, locks.
  Don't test inherited `save`, `findById`, `deleteAll`.
- Assert the query result with AssertJ. Don't mock anything in this layer.
- Never hardcode ids from the database. For "missing" cases use a large
  constant such as `999_999L`.

## Cleanup

Tests that persist data in `@BeforeEach` clean up in `@AfterEach`,
children first:

```java
@AfterEach
void tearDown() {
    cardRepository.deleteAll();
    userRepository.deleteAll();
}
```

Tests that create their data inside the test method can skip cleanup,
as long as they only use `unique*` fixtures.

## What to cover per custom query

- Found / happy path with a meaningful result.
- Nothing found: `isEmpty()`, `0`, or an empty list.
- Each filter or state condition in the query (active vs inactive, owner A vs owner B).
- Isolation: data of another parent entity must not leak into the result.