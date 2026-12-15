package com.rentproof.connection;

import java.sql.Date;
import java.sql.Timestamp;

/**
 * ConnectionRequest model representing a tenant's request to connect with a landlord's
 * property and room.
 *
 * Concepts used:
 * - OOP & Encapsulation (private fields with public getters/setters)
 * - Overloaded constructors
 * - Domain status constants
 */
public class ConnectionRequest {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";

    private int requestId;
    private int tenantId;
    private int landlordId;
    private int propertyId;
    private int roomId;
    private Date requestDate;
    private String requestStatus;
    private String remarks;
    private Timestamp processedAt;
    private Timestamp createdAt;

    // Joined display fields from tenants, properties, and rooms tables
    private String tenantName;
    private String tenantPhone;
    private String tenantEmail;
    private String propertyName;
    private String roomNumber;
    private String roomStatus;
    private double roomMonthlyRent;

    public ConnectionRequest() {
        this.requestStatus = STATUS_PENDING;
    }

    /**
     * Constructor for submitting a new connection request before DB insert.
     */
    public ConnectionRequest(int tenantId, int landlordId, int propertyId, int roomId,
                             Date requestDate, String remarks) {
        this.tenantId = tenantId;
        this.landlordId = landlordId;
        this.propertyId = propertyId;
        this.roomId = roomId;
        this.requestDate = requestDate;
        this.requestStatus = STATUS_PENDING;
        this.remarks = remarks;
    }

    /**
     * Full constructor for mapping database records.
     */
    public ConnectionRequest(int requestId, int tenantId, int landlordId, int propertyId, int roomId,
                             Date requestDate, String requestStatus, String remarks,
                             Timestamp processedAt, Timestamp createdAt) {
        this.requestId = requestId;
        this.tenantId = tenantId;
        this.landlordId = landlordId;
        this.propertyId = propertyId;
        this.roomId = roomId;
        this.requestDate = requestDate;
        this.requestStatus = requestStatus;
        this.remarks = remarks;
        this.processedAt = processedAt;
        this.createdAt = createdAt;
    }

    public int getRequestId() {
        return requestId;
    }

    public void setRequestId(int requestId) {
        this.requestId = requestId;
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

    public Date getRequestDate() {
        return requestDate;
    }

    public void setRequestDate(Date requestDate) {
        this.requestDate = requestDate;
    }

    public String getRequestStatus() {
        return requestStatus;
    }

    public void setRequestStatus(String requestStatus) {
        this.requestStatus = requestStatus;
    }

    public String getRemarks() {
        return remarks;
    }

    public void setRemarks(String remarks) {
        this.remarks = remarks;
    }

    public Timestamp getProcessedAt() {
        return processedAt;
    }

    public void setProcessedAt(Timestamp processedAt) {
        this.processedAt = processedAt;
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

    public String getTenantPhone() {
        return tenantPhone;
    }

    public void setTenantPhone(String tenantPhone) {
        this.tenantPhone = tenantPhone;
    }

    public String getTenantEmail() {
        return tenantEmail;
    }

    public void setTenantEmail(String tenantEmail) {
        this.tenantEmail = tenantEmail;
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

    public String getRoomStatus() {
        return roomStatus;
    }

    public void setRoomStatus(String roomStatus) {
        this.roomStatus = roomStatus;
    }

    public double getRoomMonthlyRent() {
        return roomMonthlyRent;
    }

    public void setRoomMonthlyRent(double roomMonthlyRent) {
        this.roomMonthlyRent = roomMonthlyRent;
    }

    @Override
    public String toString() {
        return "ConnectionRequest{" +
                "requestId=" + requestId +
                ", tenantId=" + tenantId +
                ", tenantName='" + tenantName + '\'' +
                ", propertyName='" + propertyName + '\'' +
                ", roomNumber='" + roomNumber + '\'' +
                ", requestDate=" + requestDate +
                ", requestStatus='" + requestStatus + '\'' +
                '}';
    }
}
