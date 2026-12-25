package com.waterbilling.dto;

import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MeterReadingDTO {
    private Long id;
    private Long unitId;
    private String unitNumber;
    private String blockName;
    private String ownerName;
    private Long quarterId;
    private String quarterLabel;

    // Readings
    private Double previousReading;
    private Double currentReading;
    private Double unitsConsumed;

    // Rate & Current Bill
    private BigDecimal ratePerUnit;
    private BigDecimal estimatedBill;       // units × rate

    // Previous Pending from earlier quarters
    private BigDecimal previousPending;     // carry forward unpaid

    // Current quarter bill info (if bill already generated)
    private Long billId;
    private String billNumber;
    private BigDecimal netAmountDue;        // estimatedBill + previousPending
    private BigDecimal amountPaid;          // paid so far this quarter
    private BigDecimal balance;             // netAmountDue - amountPaid (+ve=due, -ve=credit)
    private String billStatus;

    // Reading status
    private LocalDate readingDate;
    private boolean locked;
    private boolean hasReading;

    private Boolean meterReplaced = false;
private BigDecimal oldMeterFinalReading;
private Boolean meterFaulty = false;
private BigDecimal fixedAmount;


public Boolean getMeterReplaced() { return meterReplaced; }
public void setMeterReplaced(Boolean meterReplaced) { this.meterReplaced = meterReplaced; }

public BigDecimal getOldMeterFinalReading() { return oldMeterFinalReading; }
public void setOldMeterFinalReading(BigDecimal oldMeterFinalReading) { this.oldMeterFinalReading = oldMeterFinalReading; }

public Boolean getMeterFaulty() { return meterFaulty; }
public void setMeterFaulty(Boolean meterFaulty) { this.meterFaulty = meterFaulty; }

public BigDecimal getFixedAmount() { return fixedAmount; }
public void setFixedAmount(BigDecimal fixedAmount) { this.fixedAmount = fixedAmount; }
}