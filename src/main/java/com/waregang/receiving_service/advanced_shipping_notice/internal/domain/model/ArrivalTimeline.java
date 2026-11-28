package com.waregang.receiving_service.advanced_shipping_notice.internal.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Embeddable
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ArrivalTimeline {

    @Column(name = "expected_arrival_date")
    private Instant expected;

    @Column(name = "actual_arrival_date")
    private Instant actual;

    public static ArrivalTimeline of(Instant expected) {
        return new ArrivalTimeline(expected, null);
    }

    public ArrivalTimeline withActual(Instant actual) {
        return new ArrivalTimeline(this.expected, actual);
    }
}
