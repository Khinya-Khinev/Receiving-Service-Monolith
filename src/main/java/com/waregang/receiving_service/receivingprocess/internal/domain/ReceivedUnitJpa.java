package com.waregang.receiving_service.receivingprocess.internal.domain;

import com.waregang.receiving_service.common.internal.IdGenerator;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Persistable;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Getter
@NoArgsConstructor(access = AccessLevel.PACKAGE)
@Entity
@Table(name = "received_handling_units")
public class ReceivedUnitJpa implements Persistable<UUID> {

    @Id
    @Column(name = "id", updatable = false, unique = true, nullable = false, columnDefinition = "uuid")
    private UUID id;

    @Column(name = "lpn", nullable = false)
    private String lpn;

    @Column(name = "receipt_id", nullable = false, updatable = false)
    private UUID receiptId;

    @Column(name = "worker_receiving_session_id", nullable = false, updatable = false)
    private UUID workerSessionId;

    @Nullable
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private ReceivedUnitJpa parentUnit;

    @Nullable
    @Column(name = "parent_id", insertable = false, updatable = false)
    private UUID parentUnitId;

    @OneToMany(
            fetch = FetchType.LAZY,
            mappedBy = "parentUnit",
            cascade = CascadeType.ALL,
            orphanRemoval = true)
    @Fetch(FetchMode.SUBSELECT)
    private final Set<ReceivedUnitJpa> childUnits = new HashSet<>();

    @OneToMany(
            fetch = FetchType.LAZY,
            mappedBy = "containerUnit",
            cascade = CascadeType.ALL,
            orphanRemoval = true)
    @Fetch(FetchMode.SUBSELECT)
    private final Set<ReceivedContentJpa> contents = new HashSet<>();

    private ReceivedUnitJpa(
            String lpn,
            @Nullable ReceivedUnitJpa parentUnit,
            UUID workerSessionId,
            UUID receiptId
    ) {
        this.id = IdGenerator.generate();
        this.lpn = lpn;
        this.parentUnit = parentUnit;
        this.parentUnitId = parentUnit != null ? parentUnit.getId() : null;
        this.workerSessionId = workerSessionId;
        this.receiptId = receiptId;
    }

    public static ReceivedUnitJpa create(
            String lpn,
            @Nullable ReceivedUnitJpa parentUnit,
            UUID workerSessionId,
            UUID receiptId
    ) {
        return new ReceivedUnitJpa(lpn, parentUnit, workerSessionId, receiptId);
    }

    public static ReceivedUnitJpa reconstitute(
            UUID id,
            String lpn,
            @Nullable UUID parentUnitId,
            UUID workerSessionId,
            UUID receiptId
    ) {
        ReceivedUnitJpa unit = new ReceivedUnitJpa();
        unit.id = id;
        unit.lpn = lpn;
        unit.parentUnitId = parentUnitId;
        unit.workerSessionId = workerSessionId;
        unit.receiptId = receiptId;

        if (parentUnitId != null) {
            ReceivedUnitJpa parentProxy = new ReceivedUnitJpa();
            parentProxy.id = parentUnitId;
            unit.parentUnit = parentProxy;
        }

        unit.isNew = false;
        return unit;
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(this.id);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ReceivedUnitJpa other)) return false;
        return Objects.equals(this.id, other.id);
    }

    @Transient
    private boolean isNew = true;

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostPersist
    @PostLoad
    void markNotNew() {
        this.isNew = false;
    }
}
