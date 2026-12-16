package com.rentproof.verification;

import com.rentproof.util.DisplayIdFormatter;

import java.sql.Date;
import java.sql.Timestamp;

/**
 * DamageReport entity storing manually entered room damage descriptions and repair estimates.
 * Mapped to proposed table: damage_reports.
 */
public class DamageReport {

    public static final String SEVERITY_MINOR = "Minor";
    public static final String SEVERITY_MODERATE = "Moderate";
    public static final String SEVERITY_MAJOR = "Major";

    private int damageId;
    private int inspectionId;
    private int roomId;
    private int tenantId;
    private String damageDescription;
    private double estimatedRepairCost;
    private Date inspectionDate;
    private String severity;
    private String reportDetails;
    private Timestamp createdAt;

    public DamageReport() {
        this.severity = SEVERITY_MINOR;
    }

    public DamageReport(int inspectionId, int roomId, int tenantId, String damageDescription,
                        double estimatedRepairCost, Date inspectionDate, String severity, String reportDetails) {
        this.inspectionId = inspectionId;
        this.roomId = roomId;
        this.tenantId = tenantId;
        this.damageDescription = damageDescription;
        this.estimatedRepairCost = estimatedRepairCost;
        this.inspectionDate = inspectionDate;
        this.severity = (severity != null && !severity.trim().isEmpty()) ? severity.trim() : SEVERITY_MINOR;
        this.reportDetails = reportDetails;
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

    public String getDamageDescription() {
        return damageDescription;
    }

    public void setDamageDescription(String damageDescription) {
        this.damageDescription = damageDescription;
    }

    public double getEstimatedRepairCost() {
        return estimatedRepairCost;
    }

    public void setEstimatedRepairCost(double estimatedRepairCost) {
        this.estimatedRepairCost = estimatedRepairCost;
    }

    public Date getInspectionDate() {
        return inspectionDate;
    }

    public void setInspectionDate(Date inspectionDate) {
        this.inspectionDate = inspectionDate;
    }

    public String getSeverity() {
        return severity;
    }

    public void setSeverity(String severity) {
        this.severity = severity;
    }

    public String getReportDetails() {
        return reportDetails;
    }

    public void setReportDetails(String reportDetails) {
        this.reportDetails = reportDetails;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public String toString() {
        return String.format("%s | Room %s | Severity: %-8s | Est. Cost: Rs. %.2f | Date: %s | %s",
                DisplayIdFormatter.formatDamageReportId(damageId),
                DisplayIdFormatter.formatRoomId(roomId),
                severity, estimatedRepairCost, inspectionDate, damageDescription);
    }
}
