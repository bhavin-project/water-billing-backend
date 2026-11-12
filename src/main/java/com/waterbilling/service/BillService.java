package com.waterbilling.service;

import com.waterbilling.dto.BillDTO;
import com.waterbilling.dto.PaymentDTO;
import com.waterbilling.entity.*;
import com.waterbilling.enums.BillStatus;
import com.waterbilling.exception.ResourceNotFoundException;
import com.waterbilling.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class BillService {

    private final BillRepository billRepository;
    private final MeterReadingRepository meterReadingRepository;
    private final QuarterRepository quarterRepository;
    private final RateConfigService rateConfigService;

    // ===== GENERATE BILLS (Creates new bills if not present) =====
    @Transactional
    public List<Bill> generateBillsForQuarter(Long quarterId) {
        Quarter quarter = quarterRepository.findById(quarterId)
                .orElseThrow(() -> new ResourceNotFoundException("Quarter not found"));

        List<MeterReading> readings = meterReadingRepository.findByQuarterId(quarterId);
        if (readings.isEmpty()) {
            throw new IllegalArgumentException("No meter readings found. Please enter readings first.");
        }

        BigDecimal ratePerUnit = rateConfigService.getRateForDate(quarter.getStartDate());
        List<Bill> bills = new ArrayList<>();

        for (MeterReading reading : readings) {
            Optional<Bill> existingOpt = billRepository.findByUnitIdAndQuarterId(
                    reading.getUnit().getId(), quarterId);

            if (existingOpt.isPresent()) {
                bills.add(existingOpt.get());
            } else {
                bills.add(createOrUpdateBill(existingOpt.orElse(new Bill()), reading, quarter, ratePerUnit));
            }
        }
        return bills;
    }

    // ===== REGENERATE BILLS (In-place update without delete/foreign-key conflicts) =====
    @Transactional
    public List<Bill> regenerateBillsForQuarter(Long quarterId) {
        Quarter quarter = quarterRepository.findById(quarterId)
                .orElseThrow(() -> new ResourceNotFoundException("Quarter not found"));

        List<MeterReading> readings = meterReadingRepository.findByQuarterId(quarterId);
        if (readings.isEmpty()) {
            throw new IllegalArgumentException("No meter readings found to regenerate bills.");
        }

        BigDecimal ratePerUnit = rateConfigService.getRateForDate(quarter.getStartDate());
        List<Bill> updatedBills = new ArrayList<>();

        for (MeterReading reading : readings) {
            Optional<Bill> existingOpt = billRepository.findByUnitIdAndQuarterId(
                    reading.getUnit().getId(), quarterId);

            Bill bill = existingOpt.orElse(new Bill());
            updatedBills.add(createOrUpdateBill(bill, reading, quarter, ratePerUnit));
        }

        return updatedBills;
    }

    private Bill createOrUpdateBill(Bill bill, MeterReading reading, Quarter quarter, BigDecimal ratePerUnit) {
        BigDecimal totalAmt = ratePerUnit.multiply(BigDecimal.valueOf(reading.getUnitsConsumed()));
        // Use custom previousPending if user edited it, otherwise calculate from previous quarters
        BigDecimal previousBalance = (reading.getPreviousPending() != null)
                ? reading.getPreviousPending()
                : calculatePreviousBalance(reading.getUnit().getId(), quarter.getId());

        BigDecimal netAmount = totalAmt.add(previousBalance);
        BigDecimal totalAmount = netAmount;
        // System.out.println("netAmount--"+netAmount);
        BigDecimal amountPaid = (bill.getAmountPaid() != null) ? bill.getAmountPaid() : BigDecimal.ZERO;
        // System.out.println("amountPaid--" + amountPaid);
        BigDecimal balanceAmount = netAmount.subtract(amountPaid);
        // System.out.println("balanceAmount--"+balanceAmount);

        if (bill.getId() == null) {
            bill.setBillNumber("BILL-" + quarter.getYear() + "Q" + quarter.getQuarterNumber()
                    + "-" + reading.getUnit().getUnitNumber());
            bill.setUnit(reading.getUnit());
            bill.setQuarter(quarter);
            bill.setBillDate(LocalDate.now());
            bill.setDueDate(LocalDate.now().plusDays(30));
        }

        bill.setMeterReading(reading);
        bill.setUnitsConsumed(reading.getUnitsConsumed());
        bill.setRatePerUnit(ratePerUnit);
        bill.setTotalAmount(totalAmount);
        bill.setPreviousBalance(previousBalance);
        bill.setNetAmount(netAmount);
        bill.setAmountPaid(amountPaid);
        bill.setBalanceAmount(balanceAmount);

        // Calculate Status based on payment
        if (amountPaid.compareTo(BigDecimal.ZERO) == 0) {
            bill.setStatus(BillStatus.GENERATED);
        } else if (amountPaid.compareTo(netAmount) >= 0) {
            System.out.println("inelse if");
            bill.setStatus(amountPaid.compareTo(netAmount) > 0 ? BillStatus.OVERPAID : BillStatus.PAID);
        } else {
            System.out.println("inelse");
            bill.setStatus(BillStatus.PARTIALLY_PAID);
        }

        Bill savedBill = billRepository.save(bill);

        // Lock meter reading
        reading.setLocked(true);
        meterReadingRepository.save(reading);

        return savedBill;
    }

    private BigDecimal calculatePreviousBalance(Long unitId, Long currentQuarterId) {
        List<Bill> unpaidBills = billRepository.findUnpaidBillsByUnitId(unitId);
        if (unpaidBills == null || unpaidBills.isEmpty()) return BigDecimal.ZERO;

        return unpaidBills.stream()
                .filter(b -> b.getQuarter() != null && !b.getQuarter().getId().equals(currentQuarterId))
                .map(b -> b.getBalanceAmount() != null ? b.getBalanceAmount() : BigDecimal.ZERO)
                .filter(bal -> bal.compareTo(BigDecimal.ZERO) > 0)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public List<BillDTO> getBillsByQuarter(Long quarterId) {
        return billRepository.findByQuarterIdWithDetails(quarterId).stream()
                .map(this::toDTO).toList();
    }

    public List<BillDTO> getBillsByQuarterAndBlock(Long quarterId, Long blockId) {
        return billRepository.findByQuarterIdAndBlockId(quarterId, blockId).stream()
                .map(this::toDTO).toList();
    }

    public List<BillDTO> getBillsByQuarterAndStatus(Long quarterId, BillStatus status) {
        return billRepository.findByQuarterIdAndStatus(quarterId, status).stream()
                .map(this::toDTO).toList();
    }

    public List<BillDTO> getBillsByUnit(Long unitId) {
        return billRepository.findByUnitIdWithDetails(unitId).stream()
                .map(this::toDTO).toList();
    }

    public BillDTO getBillById(Long id) {
        Bill bill = billRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Bill not found"));
        return toDTO(bill);
    }

    public BillDTO toDTO(Bill bill) {
        List<PaymentDTO> paymentDTOs = new ArrayList<>();
        if (bill.getPayments() != null) {
            paymentDTOs = bill.getPayments().stream().map(p -> PaymentDTO.builder()
                    .id(p.getId())
                    .receiptNumber(p.getReceiptNumber())
                    .billId(bill.getId())
                    .amountPaid(p.getAmountPaid())
                    .paymentMode(p.getPaymentMode())
                    .transactionNumber(p.getTransactionNumber())
                    .paymentDate(p.getPaymentDate())
                    .remarks(p.getRemarks())
                    .build()
            ).toList();
        }

        return BillDTO.builder()
                .id(bill.getId())
                .billNumber(bill.getBillNumber())
                .unitId(bill.getUnit().getId())
                .unitNumber(bill.getUnit().getUnitNumber())
                .blockName(bill.getUnit().getBlock().getBlockName())
                .ownerName(bill.getUnit().getOwnerName())
                .quarterId(bill.getQuarter().getId())
                .quarterLabel(bill.getQuarter().getLabel())
                .previousReading(bill.getMeterReading().getPreviousReading())
                .currentReading(bill.getMeterReading().getCurrentReading())
                .unitsConsumed(bill.getUnitsConsumed())
                .ratePerUnit(bill.getRatePerUnit())
                .totalAmount(bill.getTotalAmount())
                .previousBalance(bill.getPreviousBalance())
                .netAmount(bill.getNetAmount())
                .amountPaid(bill.getAmountPaid())
                .balanceAmount(bill.getBalanceAmount())
                .status(bill.getStatus())
                .billDate(bill.getBillDate())
                .dueDate(bill.getDueDate())
                .payments(paymentDTOs)
                .build();
    }
}