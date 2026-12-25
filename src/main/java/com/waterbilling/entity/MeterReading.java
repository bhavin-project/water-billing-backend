package com.waterbilling.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@Entity
@Table(name = "meter_readings", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"unit_id", "quarter_id"})
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MeterReading {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unit_id", nullable = false)
    @JsonIgnoreProperties({"readings", "bills", "hibernateLazyInitializer", "handler"})
    private Unit unit;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "quarter_id", nullable = false)
    @JsonIgnoreProperties({"readings", "bills", "hibernateLazyInitializer", "handler"})
    private Quarter quarter;

    @Column(nullable = false)
    private Double previousReading;

    @Column(nullable = false)
    private Double currentReading;

    @Column(nullable = false)
    private Double unitsConsumed;

    // Stores previous pending balance (auto-calculated or manually overridden)
    @Column(precision = 10, scale = 2)
    private BigDecimal previousPending;

    private LocalDate readingDate;

    private boolean locked = false;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @Column(name = "meter_replaced")
private Boolean meterReplaced = false;

@Column(name = "old_meter_final_reading")
private BigDecimal oldMeterFinalReading;

@Column(name = "meter_faulty")
private Boolean meterFaulty = false;

@Column(name = "fixed_amount", precision = 10, scale = 2)
private BigDecimal fixedAmount;

public Boolean getMeterReplaced() { return meterReplaced; }
public void setMeterReplaced(Boolean meterReplaced) { this.meterReplaced = meterReplaced; }

public BigDecimal getOldMeterFinalReading() { return oldMeterFinalReading; }
public void setOldMeterFinalReading(BigDecimal oldMeterFinalReading) { this.oldMeterFinalReading = oldMeterFinalReading; }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
        calculateUnits();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
        calculateUnits();
    }

   // Update calculateUnits() method:
public void calculateUnits() {
    if (Boolean.TRUE.equals(this.meterFaulty)) {
        this.unitsConsumed = 0.0;
        return;
    }
    if (currentReading != null && previousReading != null) {
        this.unitsConsumed = currentReading - previousReading;
        if (this.unitsConsumed < 0) this.unitsConsumed = 0.0;
    }
}
}