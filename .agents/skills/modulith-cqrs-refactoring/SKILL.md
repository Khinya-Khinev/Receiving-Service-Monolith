---
name: modulith-cqrs-refactoring
description: >-
  Refactors module in modulith to use CQRS
---

# Spring Modulith CQRS Refactoring

Refactor a single module inside `internal/` without breaking or editing other production modules.

## Step 1: Audit Boundaries and Classify Operations

1. Identify all public module root types (e.g., `*Port.java`, public DTOs, domain events). Keep their signatures unchanged so external modules stay untouched.
2. Classify every controller endpoint and `*Port` method as:
   - **Command**: creates/mutates domain aggregate state (`@Transactional` or `Propagation.MANDATORY`).
   - **Query**: reads data or checks existence without state mutation (`@Transactional(readOnly = true)`).

## Step 2: Organize Packages and Dependencies

Target package layout inside `<module>.internal`:

- `internal.command`: Command records (`Create*Command`), aggregate mapper/factory (`*CommandMapper`), and cohesive `*CommandService`. Must NOT depend on `internal.api`.
- `internal.query`: Search criteria records (`*SearchCriteria`), `projection/*Projection` records, and cohesive `*QueryService`. Must NOT depend on `internal.api` or return JPA entities.
- `internal.adapter`: Thin `*PortAdapter` implementing the open for other modules `*Port` and delegating writes to `*CommandService` and reads to `*QueryService`. Remove the god service and dual-purpose mapper.
- `internal.infrastructure`: Keep aggregate JPA repositories for commands/existence checks; add `*QueryRepository` (+ `Impl`) for direct projections.
- `internal.api`: Controller injects only `*CommandService` and `*QueryService`. Separate write DTOs (`*Request`) from read DTOs (`*Response`) while preserving JSON field names.

See [references/patterns.md](references/patterns.md) for concrete Java templates.

## Step 3: Implement Command and Query Sides

1. **Command side**:
   - Convert API `*Request` DTOs to `*Command` records at the API boundary (e.g., `request.toCommand()`).
   - Assemble or load JPA domain aggregates, invoke domain behavior methods, and persist via the aggregate repository.
2. **Query side**:
   - Eliminate entity loading (`findById`, `@EntityGraph`, entity-to-DTO mappers) on read endpoints and read port methods.
   - Use JPQL constructor projections (`SELECT new ...Projection(...)`) for ID lookups, details sub-queries, and public port info/aggregations.
   - Specifications leave untouched
## Step 4: Update Tests and Verify

1. Update `@WebMvcTest` controller tests to mock `*CommandService` and `*QueryService` and verify the HTTP/JSON contract is unchanged.
2. Split service/mapper unit tests into `*CommandServiceTest`, `*CommandMapperTest`, `*QueryServiceTest`, and `*PortAdapterTest` (following the `spring-testing` skill).
3. Update any E2E tests that injected the removed god service.
4. Run verification:
   ```powershell
   ./mvnw test
   ```
