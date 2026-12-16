package com.rentproof.verification;

import com.rentproof.util.DisplayIdFormatter;

import java.sql.Date;
import java.sql.Timestamp;

/**
 * TenantDispute entity representing a tenant challenge to a damage report and tracking resolution status.
 * Mapped to proposed table: tenant_disputes.
 */
public class TenantDispute {

    public static final String STATUS_OPEN = "Open";
    public static final String STATUS_UNDER_REVIEW = "Under Review";
    public static final String STATUS_RESOLVED = "Resolved";
    public static final String STATUS_REJECTED = "Rejected";

    private int disputeId;
    private int damageId;
    private int inspectionId;
    private int roomId;
    private int tenantId;
    private String disputeReason;
    private double proposedCostAdjustment;
    private String disputeStatus;
    private String resolutionNotes;
    private Date raisedDate;
    private Date resolvedDate;
    private Timestamp createdAt;

    public TenantDispute() {
        this.disputeStatus = STATUS_OPEN;
    }

    public TenantDispute(int damageId, int inspectionId, int roomId, int tenantId,
                         String disputeReason, double proposedCostAdjustment, Date raisedDate) {
        this.damageId = damageId;
        this.inspectionId = inspectionId;
        this.roomId = roomId;
        this.tenantId = tenantId;
        this.disputeReason = disputeReason;
        this.proposedCostAdjustment = proposedCostAdjustment;
        this.disputeStatus = STATUS_OPEN;
        this.raisedDate = raisedDate;
    }

    public int getDisputeId() {
        return disputeId;
    }

    public void setDisputeId(int disputeId) {
        this.disputeId = disputeId;
    }

    public int getDamageId() {
        return damageId;
    }

    public void setDamageId(int damageId) {
        this.damageId = damageId;
    }

    public int getInspectionId() {
        return inspectionId;
    }

    public void setInspectionId(int inspectionId) {
        this.inspectionId = inspectionId;
    }

    public int getRoomId() {
        return roomId;
    }

    public void setRoomId(int roomId) {
        this.roomId = roomId;
    }

    public int getTenantId() {
        return tenantId;
    }

    public void setTenantId(int tenantId) {
        this.tenantId = tenantId;
    }

    public String getDisputeReason() {
        return disputeReason;
    }

    public void setDisputeReason(String disputeReason) {
        this.disputeReason = disputeReason;
    }

    public double getProposedCostAdjustment() {
        return proposedCostAdjustment;
    }

    public void setProposedCostAdjustment(double proposedCostAdjustment) {
        this.proposedCostAdjustment = proposedCostAdjustment;
    }

    public String getDisputeStatus() {
        return disputeStatus;
    }

    public void setDisputeStatus(String disputeStatus) {
        this.disputeStatus = disputeStatus;
    }

    public String getResolutionNotes() {
        return resolutionNotes;
    }

    public void setResolutionNotes(String resolutionNotes) {
        this.resolutionNotes = resolutionNotes;
    }

    public Date getRaisedDate() {
        return raisedDate;
    }

    public void setRaisedDate(Date raisedDate) {
        this.raisedDate = raisedDate;
    }

    public Date getResolvedDate() {
        return resolvedDate;
    }

    public void setResolvedDate(Date resolvedDate) {
        this.resolvedDate = resolvedDate;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    public boolean isActiveDispute() {
        return STATUS_OPEN.equalsIgnoreCase(disputeStatus)
                || STATUS_UNDER_REVIEW.equalsIgnoreCase(disputeStatus);
    }

    @Override
    public String toString() {
        return String.format("%s | Damage %s | Tenant %s | Status: %-12s | Reason: %s",
                DisplayIdFormatter.formatDisputeId(disputeId),
                DisplayIdFormatter.formatDamageReportId(damageId),
                DisplayIdFormatter.formatTenantId(tenantId),
                disputeStatus, disputeReason);
    }
}
