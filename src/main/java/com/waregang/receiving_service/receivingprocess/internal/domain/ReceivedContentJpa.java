package com.waregang.receiving_service.receivingprocess.internal.domain;

import com.waregang.receiving_service.common.internal.IdGenerator;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

import java.util.Objects;
import java.util.UUID;

@Getter
@NoArgsConstructor(access = AccessLevel.PACKAGE)
@Entity
@Table(name = "received_contents")
public class ReceivedContentJpa implements Persistable<UUID> {

    @Id
    @Column(name = "id", updatable = false, nullable = false, columnDefinition = "uuid")
    private UUID id;

    @Column(name = "sku", nullable = false)
    private String sku;

    @Column(name = "quantity", nullable = false)
    private Long quantity;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "container_unit_id")
    private ReceivedUnitJpa containerUnit;

    @Column(name = "container_unit_id", insertable = false, updatable = false)
    private UUID containerUnitId;

    private ReceivedContentJpa(String sku, Long quantity, ReceivedUnitJpa containerUnit) {
        this.id = IdGenerator.generate();
        this.sku = sku;
        this.quantity = quantity;
        this.containerUnit = containerUnit;
        this.containerUnitId = containerUnit != null ? containerUnit.getId() : null;
    }

    public static ReceivedContentJpa create(String sku, Long quantity, ReceivedUnitJpa containerUnit) {
        return new ReceivedContentJpa(sku, quantity, containerUnit);
    }

    public static ReceivedContentJpa reconstitute(UUID id, String sku, Long quantity, UUID containerUnitId) {
        ReceivedContentJpa content = new ReceivedContentJpa();
        content.id = id;
        content.sku = sku;
        content.quantity = quantity;
        content.containerUnitId = containerUnitId;

        if (containerUnitId != null) {
            ReceivedUnitJpa unitProxy = ReceivedUnitJpa.reconstitute(containerUnitId, null, null, null, null);
            content.containerUnit = unitProxy;
        }

        content.isNew = false;
        return content;
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(this.id);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ReceivedContentJpa other)) return false;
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
