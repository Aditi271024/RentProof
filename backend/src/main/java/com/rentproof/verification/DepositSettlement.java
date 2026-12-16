package com.rentproof.verification;

import com.rentproof.util.DisplayIdFormatter;

import java.sql.Date;
import java.sql.Timestamp;

/**
 * DepositSettlement entity storing final security deposit deduction calculations and refund tracking.
 * Mapped to proposed table: deposit_settlements.
 */
public class DepositSettlement {

    public static final String REFUND_PENDING = "Pending";
    public static final String REFUND_ON_HOLD = "On Hold (Disputed)";
    public static final String REFUND_APPROVED = "Approved";
    public static final String REFUND_COMPLETED = "Refunded";

    private int settlementId;
    private int tenantId;
    private int roomId;
    private int inspectionId;
    private double securityDepositAmount;
    private double damageDeductionAmount;
    private double additionalDeductionAmount;
    private double totalDeductionAmount;
    private double refundAmount;
    private double balanceDueFromTenant;
    private String deductionReason;
    private String settlementDetails;
    private String refundStatus;
    private Date settlementDate;
    private Timestamp createdAt;

    // Display fields
    private String tenantName;
    private String roomNumber;

    public DepositSettlement() {
        this.refundStatus = REFUND_PENDING;
    }

    public DepositSettlement(int tenantId, int roomId, int inspectionId,
                             double securityDepositAmount, double damageDeductionAmount,
                             double additionalDeductionAmount, String deductionReason,
                             String settlementDetails, String refundStatus, Date settlementDate) {
        this.tenantId = tenantId;
        this.roomId = roomId;
        this.inspectionId = inspectionId;
        this.securityDepositAmount = securityDepositAmount;
        this.damageDeductionAmount = damageDeductionAmount;
        this.additionalDeductionAmount = additionalDeductionAmount;
        this.deductionReason = deductionReason;
        this.settlementDetails = settlementDetails;
        this.refundStatus = (refundStatus != null && !refundStatus.trim().isEmpty())
                ? refundStatus.trim() : REFUND_PENDING;
        this.settlementDate = settlementDate;
        recalculateTotals();
    }

    /**
     * Recomputes total deduction, refundable amount, and excess balance due if deductions exceed deposit.
     */
    public final void recalculateTotals() {
        this.totalDeductionAmount = Math.max(0.0, damageDeductionAmount) + Math.max(0.0, additionalDeductionAmount);
        double net = securityDepositAmount - totalDeductionAmount;
        if (net >= 0) {
            this.refundAmount = net;
            this.balanceDueFromTenant = 0.0;
        } else {
            this.refundAmount = 0.0;
            this.balanceDueFromTenant = Math.abs(net);
        }
    }

    public int getSettlementId() {
        return settlementId;
    }

    public void setSettlementId(int settlementId) {
        this.settlementId = settlementId;
    }

    public int getTenantId() {
        return tenantId;
    }

    public void setTenantId(int tenantId) {
        this.tenantId = tenantId;
    }

    public int getRoomId() {
        return roomId;
    }

    public void setRoomId(int roomId) {
        this.roomId = roomId;
    }

    public int getInspectionId() {
        return inspectionId;
    }

    public void setInspectionId(int inspectionId) {
        this.inspectionId = inspectionId;
    }

    public double getSecurityDepositAmount() {
        return securityDepositAmount;
    }

    public void setSecurityDepositAmount(double securityDepositAmount) {
        this.securityDepositAmount = securityDepositAmount;
    }

    public double getDamageDeductionAmount() {
        return damageDeductionAmount;
    }

    public void setDamageDeductionAmount(double damageDeductionAmount) {
        this.damageDeductionAmount = damageDeductionAmount;
    }

    public double getAdditionalDeductionAmount() {
        return additionalDeductionAmount;
    }

    public void setAdditionalDeductionAmount(double additionalDeductionAmount) {
        this.additionalDeductionAmount = additionalDeductionAmount;
    }

    public double getTotalDeductionAmount() {
        return totalDeductionAmount;
    }

    public void setTotalDeductionAmount(double totalDeductionAmount) {
        this.totalDeductionAmount = totalDeductionAmount;
    }

    public double getRefundAmount() {
        return refundAmount;
    }

    public void setRefundAmount(double refundAmount) {
        this.refundAmount = refundAmount;
    }

    public double getBalanceDueFromTenant() {
        return balanceDueFromTenant;
    }

    public void setBalanceDueFromTenant(double balanceDueFromTenant) {
        this.balanceDueFromTenant = balanceDueFromTenant;
    }

    public String getDeductionReason() {
        return deductionReason;
    }

    public void setDeductionReason(String deductionReason) {
        this.deductionReason = deductionReason;
    }

    public String getSettlementDetails() {
        return settlementDetails;
    }

    public void setSettlementDetails(String settlementDetails) {
        this.settlementDetails = settlementDetails;
    }

    public String getRefundStatus() {
        return refundStatus;
    }

    public void setRefundStatus(String refundStatus) {
        this.refundStatus = refundStatus;
    }

    public Date getSettlementDate() {
        return settlementDate;
    }

    public void setSettlementDate(Date settlementDate) {
        this.settlementDate = settlementDate;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    public String getTenantName() {
        return tenantName;
    }

    public void setTenantName(String tenantName) {
        this.tenantName = tenantName;
    }

    public String getRoomNumber() {
        return roomNumber;
    }

    public void setRoomNumber(String roomNumber) {
        this.roomNumber = roomNumber;
    }

    @Override
    public String toString() {
        return String.format(
                "%s | Tenant %s | Room %s | Deposit: Rs.%.2f | Deduction: Rs.%.2f | Refund: Rs.%.2f | Status: %s",
                DisplayIdFormatter.formatDepositSettlementId(settlementId),
                DisplayIdFormatter.formatTenantId(tenantId),
                DisplayIdFormatter.formatRoomId(roomId),
                securityDepositAmount, totalDeductionAmount, refundAmount, refundStatus);
    }
}
