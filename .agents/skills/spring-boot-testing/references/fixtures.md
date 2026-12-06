# Test fixtures

Test data is created only via fixtures

## Layout example

```
fixtures/
├── *Entity*ReflectionHelper.java               # reflection helpers (id, audit fields)
└── *domain entity*/*Fixtures.java              # one `*Fixtures` class per entity, in its own subpackage.
```

## Conventions

- `public final class` with a `private` constructor.
- Public `DEFAULT_*` constants for every field, used in assertions
  (`UserFixtures.DEFAULT_NAME`) so tests never repeat literals.
- A `*Builder()` method returns a pre-filled builder, so tests override only
  the field they care about.
- Static factory methods for common states.
- A `private static final AtomicLong SEQUENCE` generates unique business keys
  (email, card number) when uniqueness matters.
- If entities are related and these relations are tested -> use something like AFixtures.defaultB(b) in builder
