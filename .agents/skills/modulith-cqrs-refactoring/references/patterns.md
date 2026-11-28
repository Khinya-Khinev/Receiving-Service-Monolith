# CQRS Refactoring Code Patterns

## 1. Public Port Adapter (`internal.application`)

Keep the public `*Port` intact and route calls to the command or query service:

```java
@Component
@RequiredArgsConstructor
public class AsnPortAdapter implements AsnPort {

    private final AsnCommandService commandService;
    private final AsnQueryService queryService;

    @Override
    public AsnInfo findAndMarkAsArrived(String asnNumber, String managerWarehouseId) {
        return commandService.markAsArrived(asnNumber, managerWarehouseId);
    }

    @Override
    public AsnInfo getAsnInfoById(UUID asnId) {
        return queryService.getAsnInfoById(asnId);
    }
}
```

## 2. Direct JPQL Constructor Projections (`internal.infrastructure`)

Use JPQL `SELECT new ...` to avoid hydrating JPA entities on reads:

```java
@Query("""
        SELECT new com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnSummaryProjection(
            a.id,
            a.asnNumber,
            a.vendorName,
            a.status,
            a.arrivalTimeline.expected,
            a.arrivalTimeline.actual
        )
        FROM
            AdvancedShippingNoticeJpa a
        WHERE
            a.id = :asnId
        """)
Optional<AsnSummaryProjection> findSummaryById(@Param("asnId") UUID asnId);
```