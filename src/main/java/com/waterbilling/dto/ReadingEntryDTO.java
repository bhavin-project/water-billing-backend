package com.waterbilling.dto;

import lombok.*;
import java.math.BigDecimal;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ReadingEntryDTO {
    private Long unitId;
    private Long quarterId;
    private Double currentReading;
    private BigDecimal previousPending; // Editable previous pending amount
    private Boolean meterReplaced = false;
    private Boolean meterFaulty = false;
private BigDecimal fixedAmount;

}