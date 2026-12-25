package com.waterbilling.service;

import com.waterbilling.dto.*;
import com.waterbilling.entity.*;
import com.waterbilling.exception.ResourceNotFoundException;
import com.waterbilling.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MeterReadingService {

    private final MeterReadingRepository meterReadingRepository;
    private final UnitRepository unitRepository;
    private final QuarterRepository quarterRepository;
    private final RateConfigService rateConfigService;
    private final BillRepository billRepository;

    private static final Double INITIAL_METER_READING = 0.0;

    public Quarter getOrCreateQuarter(Integer year, Integer quarterNumber) {
        return quarterRepository.findByYearAndQuarterNumber(year, quarterNumber)
                .orElseGet(() -> {
                    Quarter q = new Quarter();
                    q.setYear(year);
                    q.setQuarterNumber(quarterNumber);
                    int startMonth = (quarterNumber - 1) * 3 + 1;
                    int endMonth = startMonth + 2;
                    q.setStartDate(LocalDate.of(year, startMonth, 1));
                    q.setEndDate(LocalDate.of(year, endMonth, 1).plusMonths(1).minusDays(1));
                    String[] qLabels = {"Jan-Mar", "Apr-Jun", "Jul-Sep", "Oct-Dec"};
                    q.setLabel("Q" + quarterNumber + "-" + year + " (" + qLabels[quarterNumber - 1] + ")");
                    q.setClosed(false);
                    return quarterRepository.save(q);
                });
    }

    public List<Quarter> getAllQuarters() {
        return quarterRepository.findAllByOrderByYearDescQuarterNumberDesc();
    }

    public ReadingFormDataDTO getReadingFormData(Long quarterId, Long blockId) {
        System.out.println("Fetching reading form data for quarterId: " + quarterId + ", blockId: " + blockId);
        Quarter quarter = quarterRepository.findById(quarterId)
                .orElseThrow(() -> new ResourceNotFoundException("Quarter not found"));

        BigDecimal currentRate = rateConfigService.getRateForDate(quarter.getStartDate());

        List<Unit> units = (blockId != null && blockId > 0)
                ? unitRepository.findByBlockIdAndActiveTrue(blockId)
                : unitRepository.findAllActiveWithBlock();

        Map<Long, MeterReading> existingReadingsMap = meterReadingRepository
                .findByQuarterId(quarterId).stream()
                .collect(Collectors.toMap(mr -> mr.getUnit().getId(), mr -> mr));

        Map<Long, Bill> existingBillsMap = billRepository.findByQuarterId(quarterId).stream()
                .collect(Collectors.toMap(b -> b.getUnit().getId(), b -> b));

        List<MeterReadingDTO> readingDTOs = new ArrayList<>();
        BigDecimal sumPreviousPending = BigDecimal.ZERO;
        BigDecimal sumEstimatedBill = BigDecimal.ZERO;
        BigDecimal sumPaid = BigDecimal.ZERO;
        BigDecimal sumBalance = BigDecimal.ZERO;

        for (Unit unit : units) {
            System.out.println("Processing unit: " + unit.getUnitNumber() + " (ID: " + unit.getId() + ")");
            MeterReadingDTO dto = new MeterReadingDTO();
            dto.setUnitId(unit.getId());
            dto.setUnitNumber(unit.getUnitNumber());
            dto.setBlockName(unit.getBlock().getBlockName());
            dto.setOwnerName(unit.getOwnerName());
            dto.setQuarterId(quarterId);
            dto.setQuarterLabel(quarter.getLabel());
            dto.setRatePerUnit(currentRate);

            MeterReading existing = existingReadingsMap.get(unit.getId());
            Bill existingBill = existingBillsMap.get(unit.getId());

            // 1. Fetch previous pending
            BigDecimal previousPending;
            if (existing != null && existing.getPreviousPending() != null) {
                previousPending = existing.getPreviousPending();
                System.out.println("previousPending for unit " + unit.getUnitNumber() + ": " + previousPending);
            } else {
                previousPending = calculatePreviousPending(unit.getId(), quarterId);
                System.out.println("Calculated previousPending for unit " + unit.getUnitNumber() + ": " + previousPending);
            }
            dto.setPreviousPending(previousPending);
            sumPreviousPending = sumPreviousPending.add(previousPending);

            if (existing != null) {
                dto.setId(existing.getId());
                dto.setPreviousReading(existing.getPreviousReading());
                dto.setCurrentReading(existing.getCurrentReading());
                dto.setUnitsConsumed(existing.getUnitsConsumed());
                dto.setReadingDate(existing.getReadingDate());
                dto.setLocked(existing.isLocked());
                dto.setHasReading(true);
                dto.setMeterReplaced(Boolean.TRUE.equals(existing.getMeterReplaced()));
boolean isFaulty = Boolean.TRUE.equals(existing.getMeterFaulty());
dto.setMeterFaulty(isFaulty);
dto.setFixedAmount(existing.getFixedAmount());

              
              
BigDecimal estimated = isFaulty
        ? (existing.getFixedAmount() != null ? existing.getFixedAmount() : BigDecimal.ZERO)
        : currentRate.multiply(BigDecimal.valueOf(existing.getUnitsConsumed()));
dto.setEstimatedBill(estimated);
sumEstimatedBill = sumEstimatedBill.add(estimated);
            } else {
                Double prevReading = getLastCurrentReading(unit.getId());
                dto.setPreviousReading(prevReading);
                dto.setCurrentReading(prevReading);
                dto.setUnitsConsumed(0.0);
                dto.setEstimatedBill(BigDecimal.ZERO);
                dto.setLocked(false);
                dto.setHasReading(false);
                dto.setMeterReplaced(false);
                
dto.setMeterFaulty(false);
dto.setFixedAmount(BigDecimal.ZERO);

            }

            if (existingBill != null) {
                dto.setBillId(existingBill.getId());
                dto.setBillNumber(existingBill.getBillNumber());
                dto.setNetAmountDue(existingBill.getNetAmount());
                dto.setAmountPaid(existingBill.getAmountPaid());
                dto.setBalance(existingBill.getBalanceAmount());
                dto.setBillStatus(existingBill.getStatus().name());
                sumPaid = sumPaid.add(existingBill.getAmountPaid());
                sumBalance = sumBalance.add(existingBill.getBalanceAmount());
            } else {
                BigDecimal netDue = dto.getEstimatedBill().add(previousPending);
                dto.setNetAmountDue(netDue);
                dto.setAmountPaid(BigDecimal.ZERO);
                dto.setBalance(netDue);
                dto.setBillStatus("NOT_GENERATED");
                sumBalance = sumBalance.add(netDue);
            }

            readingDTOs.add(dto);
        }

        readingDTOs.sort(Comparator.comparing(MeterReadingDTO::getBlockName)
                .thenComparing(MeterReadingDTO::getUnitNumber));

        int entered = (int) readingDTOs.stream().filter(MeterReadingDTO::isHasReading).count();
        int locked = (int) readingDTOs.stream().filter(MeterReadingDTO::isLocked).count();

        return ReadingFormDataDTO.builder()
                .quarterId(quarterId)
                .quarterLabel(quarter.getLabel())
                .currentRate(currentRate)
                .readings(readingDTOs)
                .totalUnits(readingDTOs.size())
                .readingsEntered(entered)
                .readingsPending(readingDTOs.size() - entered)
                .lockedCount(locked)
                .unlockedCount(entered - locked)
                .totalPreviousPending(sumPreviousPending)
                .totalEstimatedBill(sumEstimatedBill)
                .totalPaid(sumPaid)
                .totalBalance(sumBalance)
                .billsGenerated(!existingBillsMap.isEmpty())
                .build();
    }

    private BigDecimal calculatePreviousPending(Long unitId, Long currentQuarterId) {
        List<Bill> allBills = billRepository.findByUnitIdWithDetails(unitId);
        if (allBills == null || allBills.isEmpty()) return BigDecimal.ZERO;

        return allBills.stream()
                .filter(b -> b.getQuarter() != null && !b.getQuarter().getId().equals(currentQuarterId))
                .map(b -> b.getBalanceAmount() != null ? b.getBalanceAmount() : BigDecimal.ZERO)
                // .filter(bal -> bal.compareTo(BigDecimal.ZERO) > 0)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    

    public Double getLastCurrentReading(Long unitId) {
        return meterReadingRepository.findLatestByUnitId(unitId)
                .map(MeterReading::getCurrentReading)
                .orElse(INITIAL_METER_READING);
    }

    /*@Transactional
    public MeterReadingDTO saveSingleReading(ReadingEntryDTO dto) {
        Unit unit = unitRepository.findById(dto.getUnitId())
                .orElseThrow(() -> new ResourceNotFoundException("Unit not found: " + dto.getUnitId()));

        Quarter quarter = quarterRepository.findById(dto.getQuarterId())
                .orElseThrow(() -> new ResourceNotFoundException("Quarter not found: " + dto.getQuarterId()));

        Optional<MeterReading> existingOpt = meterReadingRepository
                .findByUnitIdAndQuarterId(unit.getId(), quarter.getId());

        Double previousReading;
        if (existingOpt.isPresent()) {
            previousReading = existingOpt.get().getPreviousReading();
        } else {
            previousReading = getLastCurrentReadingBeforeQuarter(unit.getId(), quarter);
        }

        Double currentReading = dto.getCurrentReading() != null ? dto.getCurrentReading() : previousReading;

        if (currentReading < previousReading) {
            throw new IllegalArgumentException(
                    "Current reading (" + currentReading +
                    ") cannot be less than previous reading (" + previousReading +
                    ") for unit " + unit.getUnitNumber());
        }

        MeterReading reading;
        if (existingOpt.isPresent()) {
            reading = existingOpt.get();
            reading.setPreviousReading(previousReading);
            reading.setCurrentReading(currentReading);
            if (dto.getPreviousPending() != null) {
                reading.setPreviousPending(dto.getPreviousPending());
            }
        } else {
            reading = new MeterReading();
            reading.setUnit(unit);
            reading.setQuarter(quarter);
            reading.setPreviousReading(previousReading);
            reading.setCurrentReading(currentReading);
            reading.setPreviousPending(dto.getPreviousPending() != null ? dto.getPreviousPending() : BigDecimal.ZERO);
            reading.setReadingDate(LocalDate.now());
        }

        reading.calculateUnits();
        reading.setLocked(true);
        reading = meterReadingRepository.save(reading);

        BigDecimal rate = rateConfigService.getRateForDate(quarter.getStartDate());
        return buildFullDTO(reading, rate, quarter.getId());
    } */

        @Transactional
    public MeterReadingDTO saveSingleReading(ReadingEntryDTO dto) {
        Unit unit = unitRepository.findById(dto.getUnitId())
                .orElseThrow(() -> new ResourceNotFoundException("Unit not found: " + dto.getUnitId()));

        Quarter quarter = quarterRepository.findById(dto.getQuarterId())
                .orElseThrow(() -> new ResourceNotFoundException("Quarter not found: " + dto.getQuarterId()));

        Optional<MeterReading> existingOpt = meterReadingRepository
                .findByUnitIdAndQuarterId(unit.getId(), quarter.getId());

        // 1. Check flags
        boolean isReplaced = Boolean.TRUE.equals(dto.getMeterReplaced());
        boolean isFaulty = Boolean.TRUE.equals(dto.getMeterFaulty());

        // 2. Fetch baseline previous reading from DB
        Double previousReadingFromDb;
        if (existingOpt.isPresent() && !Boolean.TRUE.equals(existingOpt.get().getMeterReplaced())) {
            previousReadingFromDb = existingOpt.get().getPreviousReading();
        } else {
            // Pulls actual prior quarter's reading (also restores it if "New Meter" was unchecked on edit)
            previousReadingFromDb = getLastCurrentReadingBeforeQuarter(unit.getId(), quarter);
        }

        // If replaced, new meter baseline starts at 0.0
        Double effectivePreviousReading = isReplaced ? 0.0 : (previousReadingFromDb != null ? previousReadingFromDb : 0.0);
        Double currentReading = dto.getCurrentReading() != null ? dto.getCurrentReading() : effectivePreviousReading;

        // 3. Validation: Bypass reading comparison if meter is replaced OR faulty
        if (!isReplaced && !isFaulty && currentReading < effectivePreviousReading) {
            throw new IllegalArgumentException(
                    "Current reading (" + currentReading +
                    ") cannot be less than previous reading (" + effectivePreviousReading +
                    ") for unit " + unit.getUnitNumber());
        }

        if (isFaulty && (dto.getFixedAmount() == null || dto.getFixedAmount().compareTo(BigDecimal.ZERO) < 0)) {
            throw new IllegalArgumentException(
                    "Please enter a valid fixed amount for faulty meter on unit " + unit.getUnitNumber());
        }

        // 4. Save/Update reading
        MeterReading reading;
        if (existingOpt.isPresent()) {
            reading = existingOpt.get();
            reading.setPreviousReading(effectivePreviousReading);
            reading.setCurrentReading(currentReading);
            reading.setMeterReplaced(isReplaced);
            reading.setMeterFaulty(isFaulty);
            reading.setFixedAmount(isFaulty ? dto.getFixedAmount() : null);
            if (dto.getPreviousPending() != null) {
                reading.setPreviousPending(dto.getPreviousPending());
            }
        } else {
            reading = new MeterReading();
            reading.setUnit(unit);
            reading.setQuarter(quarter);
            reading.setPreviousReading(effectivePreviousReading);
            reading.setCurrentReading(currentReading);
            reading.setMeterReplaced(isReplaced);
            reading.setMeterFaulty(isFaulty);
            reading.setFixedAmount(isFaulty ? dto.getFixedAmount() : null);
            reading.setPreviousPending(dto.getPreviousPending() != null ? dto.getPreviousPending() : BigDecimal.ZERO);
            reading.setReadingDate(LocalDate.now());
        }

        // 5. Calculates units (sets to 0.0 automatically if meterFaulty is true)
        reading.calculateUnits();
        reading.setLocked(true);
        reading = meterReadingRepository.save(reading);

        BigDecimal rate = rateConfigService.getRateForDate(quarter.getStartDate());
        return buildFullDTO(reading, rate, quarter.getId());
    }


    @Transactional
    public List<MeterReadingDTO> saveBulkReadings(BulkReadingEntryDTO dto) {
        List<MeterReadingDTO> saved = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        for (ReadingEntryDTO entry : dto.getReadings()) {
            entry.setQuarterId(dto.getQuarterId());
            try {
                saved.add(saveSingleReading(entry));
            } catch (Exception e) {
                errors.add("Unit " + entry.getUnitId() + ": " + e.getMessage());
            }
        }

        if (!errors.isEmpty() && saved.isEmpty()) {
            throw new IllegalArgumentException("All readings failed: " + String.join("; ", errors));
        }
        return saved;
    }

    @Transactional
    public MeterReadingDTO unlockReading(Long readingId) {
        MeterReading reading = meterReadingRepository.findById(readingId)
                .orElseThrow(() -> new ResourceNotFoundException("Reading not found with ID: " + readingId));

        reading.setLocked(false);
        reading = meterReadingRepository.save(reading);

        BigDecimal rate = rateConfigService.getRateForDate(
                reading.getQuarter() != null ? reading.getQuarter().getStartDate() : LocalDate.now()
        );
        return buildFullDTO(reading, rate, reading.getQuarter().getId());
    }

    @Transactional
    public MeterReadingDTO lockReading(Long readingId) {
        MeterReading reading = meterReadingRepository.findById(readingId)
                .orElseThrow(() -> new ResourceNotFoundException("Reading not found with ID: " + readingId));

        reading.setLocked(true);
        reading = meterReadingRepository.save(reading);

        BigDecimal rate = rateConfigService.getRateForDate(
                reading.getQuarter() != null ? reading.getQuarter().getStartDate() : LocalDate.now()
        );
        return buildFullDTO(reading, rate, reading.getQuarter().getId());
    }

    private Double getLastCurrentReadingBeforeQuarter(Long unitId, Quarter currentQuarter) {
        return meterReadingRepository.findLatestByUnitId(unitId)
                .map(mr -> {
                    if (mr.getQuarter().getId().equals(currentQuarter.getId())) {
                        List<MeterReading> allReadings = meterReadingRepository
                                .findByUnitIdOrderByQuarterDesc(unitId);
                        if (allReadings.size() > 1) {
                            return allReadings.get(1).getCurrentReading();
                        }
                        return mr.getPreviousReading();
                    }
                    return mr.getCurrentReading();
                })
                .orElse(INITIAL_METER_READING);
    }

        private MeterReadingDTO buildFullDTO(MeterReading reading, BigDecimal rate, Long quarterId) {
        boolean isFaulty = Boolean.TRUE.equals(reading.getMeterFaulty());
        boolean isReplaced = Boolean.TRUE.equals(reading.getMeterReplaced());

        BigDecimal estimated = isFaulty
                ? (reading.getFixedAmount() != null ? reading.getFixedAmount() : BigDecimal.ZERO)
                : rate.multiply(BigDecimal.valueOf(reading.getUnitsConsumed()));

        BigDecimal previousPending = reading.getPreviousPending() != null
                ? reading.getPreviousPending()
                : calculatePreviousPending(reading.getUnit().getId(), quarterId);
        BigDecimal netDue = estimated.add(previousPending);

        MeterReadingDTO dto = MeterReadingDTO.builder()
                .id(reading.getId())
                .unitId(reading.getUnit().getId())
                .unitNumber(reading.getUnit().getUnitNumber())
                .blockName(reading.getUnit().getBlock().getBlockName())
                .ownerName(reading.getUnit().getOwnerName())
                .quarterId(quarterId)
                .quarterLabel(reading.getQuarter().getLabel())
                .previousReading(reading.getPreviousReading())
                .currentReading(reading.getCurrentReading())
                .unitsConsumed(reading.getUnitsConsumed())
                .ratePerUnit(rate)
                .estimatedBill(estimated)
                .previousPending(previousPending)
                .netAmountDue(netDue)
                .amountPaid(BigDecimal.ZERO)
                .balance(netDue)
                .billStatus("NOT_GENERATED")
                .readingDate(reading.getReadingDate())
                .locked(reading.isLocked())
                .hasReading(true)
                .meterReplaced(isReplaced)
                .meterFaulty(isFaulty)
                .fixedAmount(reading.getFixedAmount())
                .build();

        Optional<Bill> billOpt = billRepository.findByUnitIdAndQuarterId(
                reading.getUnit().getId(), quarterId);
        if (billOpt.isPresent()) {
            Bill bill = billOpt.get();
            dto.setBillId(bill.getId());
            dto.setBillNumber(bill.getBillNumber());
            dto.setNetAmountDue(bill.getNetAmount());
            dto.setAmountPaid(bill.getAmountPaid());
            dto.setBalance(bill.getBalanceAmount());
            dto.setBillStatus(bill.getStatus().name());
        }

        return dto;
    }


    public List<MeterReadingDTO> getReadingsByQuarter(Long quarterId) {
        BigDecimal rate = BigDecimal.ZERO;
        Optional<Quarter> qOpt = quarterRepository.findById(quarterId);
        if (qOpt.isPresent()) {
            rate = rateConfigService.getRateForDate(qOpt.get().getStartDate());
        }
        BigDecimal finalRate = rate;
        Long qId = quarterId;
        return meterReadingRepository.findByQuarterIdWithUnit(quarterId).stream()
                .map(mr -> buildFullDTO(mr, finalRate, qId)).toList();
    }

    public List<MeterReadingDTO> getReadingsByUnit(Long unitId) {
        return meterReadingRepository.findByUnitIdOrderByQuarterDesc(unitId).stream()
                .map(mr -> {
                    BigDecimal rate = rateConfigService.getRateForDate(mr.getQuarter().getStartDate());
                    return buildFullDTO(mr, rate, mr.getQuarter().getId());
                }).toList();
    }
}