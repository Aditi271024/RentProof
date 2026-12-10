package com.rentproof.complaint;

import java.sql.Date;
import java.sql.Timestamp;

/**
 * MaintenanceComplaint model representing a maintenance issue submitted by a tenant
 * and tracked through resolution by a landlord.
 *
 * Allowed Statuses: Pending, In Progress, Resolved
 */
public class MaintenanceComplaint {

    public static final String STATUS_PENDING = "Pending";
    public static final String STATUS_IN_PROGRESS = "In Progress";
    public static final String STATUS_RESOLVED = "Resolved";

    private int complaintId;
    private int tenantId;
    private int landlordId;
    private int propertyId;
    private int roomId;
    private String category;
    private String description;
    private Date submissionDate;
    private String complaintStatus;
    private String resolutionNotes;
    private Timestamp updatedAt;

    // Joined display fields from tenants, properties, rooms tables
    private String tenantName;
    private String tenantPhone;
    private String propertyName;
    private String roomNumber;

    public MaintenanceComplaint() {
        this.complaintStatus = STATUS_PENDING;
    }

    /**
     * Constructor for tenant complaint submission before database insert.
     */
    public MaintenanceComplaint(int tenantId, int landlordId, int propertyId, int roomId,
                                String category, String description, Date submissionDate) {
        this.tenantId = tenantId;
        this.landlordId = landlordId;
        this.propertyId = propertyId;
        this.roomId = roomId;
        this.category = category;
        this.description = description;
        this.submissionDate = submissionDate;
        this.complaintStatus = STATUS_PENDING;
    }

    /**
     * Full constructor for mapping database rows.
     */
    public MaintenanceComplaint(int complaintId, int tenantId, int landlordId, int propertyId, int roomId,
                                String category, String description, Date submissionDate,
                                String complaintStatus, String resolutionNotes, Timestamp updatedAt) {
        this.complaintId = complaintId;
        this.tenantId = tenantId;
        this.landlordId = landlordId;
        this.propertyId = propertyId;
        this.roomId = roomId;
        this.category = category;
        this.description = description;
        this.submissionDate = submissionDate;
        this.complaintStatus = complaintStatus;
        this.resolutionNotes = resolutionNotes;
        this.updatedAt = updatedAt;
    }

    public int getComplaintId() {
        return complaintId;
    }

    public void setComplaintId(int complaintId) {
        this.complaintId = complaintId;
    }

    public int getTenantId() {
        return tenantId;
    }

    public void setTenantId(int tenantId) {
        this.tenantId = tenantId;
    }

    public int getLandlordId() {
        return landlordId;
    }

    public void setLandlordId(int landlordId) {
        this.landlordId = landlordId;
    }

    public int getPropertyId() {
        return propertyId;
    }

    public void setPropertyId(int propertyId) {
        this.propertyId = propertyId;
    }

    public int getRoomId() {
        return roomId;
    }

    public void setRoomId(int roomId) {
        this.roomId = roomId;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Date getSubmissionDate() {
        return submissionDate;
    }

    public void setSubmissionDate(Date submissionDate) {
        this.submissionDate = submissionDate;
    }

    public String getComplaintStatus() {
        return complaintStatus;
    }

    public void setComplaintStatus(String complaintStatus) {
        this.complaintStatus = complaintStatus;
    }

    public String getResolutionNotes() {
        return resolutionNotes;
    }

    public void setResolutionNotes(String resolutionNotes) {
        this.resolutionNotes = resolutionNotes;
    }

    public Timestamp getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Timestamp updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getTenantName() {
        return tenantName;
    }

    public void setTenantName(String tenantName) {
        this.tenantName = tenantName;
    }

    public String getTenantPhone() {
        return tenantPhone;
    }

    public void setTenantPhone(String tenantPhone) {
        this.tenantPhone = tenantPhone;
    }

    public String getPropertyName() {
        return propertyName;
    }

    public void setPropertyName(String propertyName) {
        this.propertyName = propertyName;
    }

    public String getRoomNumber() {
        return roomNumber;
    }

    public void setRoomNumber(String roomNumber) {
        this.roomNumber = roomNumber;
    }

    @Override
    public String toString() {
        return "MaintenanceComplaint{" +
                "complaintId=" + complaintId +
                ", tenantName='" + tenantName + '\'' +
                ", propertyName='" + propertyName + '\'' +
                ", roomNumber='" + roomNumber + '\'' +
                ", category='" + category + '\'' +
                ", submissionDate=" + submissionDate +
                ", complaintStatus='" + complaintStatus + '\'' +
                '}';
    }
}
