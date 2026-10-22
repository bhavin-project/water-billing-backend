package com.waterbilling.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.util.List;

@Entity
@Table(name = "quarters")
public class Quarter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Integer year;
    private Integer quarterNumber;
    private LocalDate startDate;
    private LocalDate endDate;
    private String label;
    private boolean closed;

    @OneToMany(mappedBy = "quarter")
    @JsonIgnore  // <--- PREVENTS 500 CIRCULAR JSON ERROR
    private List<MeterReading> meterReadings;

    @OneToMany(mappedBy = "quarter")
    @JsonIgnore  // <--- PREVENTS 500 CIRCULAR JSON ERROR
    private List<Bill> bills;

    public Quarter() {}

    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Integer getYear() { return year; }
    public void setYear(Integer year) { this.year = year; }
    public Integer getQuarterNumber() { return quarterNumber; }
    public void setQuarterNumber(Integer quarterNumber) { this.quarterNumber = quarterNumber; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public boolean isClosed() { return closed; }
    public void setClosed(boolean closed) { this.closed = closed; }
    public List<MeterReading> getMeterReadings() { return meterReadings; }
    public void setMeterReadings(List<MeterReading> meterReadings) { this.meterReadings = meterReadings; }
    public List<Bill> getBills() { return bills; }
    public void setBills(List<Bill> bills) { this.bills = bills; }
}