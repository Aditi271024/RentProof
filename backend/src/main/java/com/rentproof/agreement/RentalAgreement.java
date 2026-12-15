package com.rentproof.agreement;

import java.sql.Date;
import java.sql.Timestamp;

/**
 * RentalAgreement model representing a structured lease/rental agreement record
 * between a landlord and a tenant for a specific property and room.
 *
 * Note: Stores structured agreement metadata (dates, rent, deposit, status, terms summary).
 * File/PDF upload is intentionally not included in this console release.
 */
public class RentalAgreement {

    public static final String STATUS_DRAFT = "Draft";
    public static final String STATUS_ACTIVE = "Active";
    public static final String STATUS_EXPIRED = "Expired";
    public static final String STATUS_TERMINATED = "Terminated";

    private int agreementId;
    private int tenantId;
    private int landlordId;
    private int propertyId;
    private int roomId;
    private Date startDate;
    private Date endDate;
    private double monthlyRent;
    private double securityDeposit;
    private String agreementStatus;
    private String termsSummary;
    private Timestamp createdAt;

    // Joined display fields
    private String tenantName;
    private String tenantPhone;
    private String landlordName;
    private String propertyName;
    private String roomNumber;

    public RentalAgreement() {
        this.agreementStatus = STATUS_ACTIVE;
    }

    /**
     * Constructor for creating a new rental agreement record before DB insert.
     */
    public RentalAgreement(int tenantId, int landlordId, int propertyId, int roomId,
                           Date startDate, Date endDate, double monthlyRent,
                           double securityDeposit, String agreementStatus, String termsSummary) {
        this.tenantId = tenantId;
        this.landlordId = landlordId;
        this.propertyId = propertyId;
        this.roomId = roomId;
        this.startDate = startDate;
        this.endDate = endDate;
        this.monthlyRent = monthlyRent;
        this.securityDeposit = securityDeposit;
        this.agreementStatus = (agreementStatus != null && !agreementStatus.trim().isEmpty())
                ? agreementStatus : STATUS_ACTIVE;
        this.termsSummary = termsSummary;
    }

    /**
     * Full constructor for mapping existing database records.
     */
    public RentalAgreement(int agreementId, int tenantId, int landlordId, int propertyId, int roomId,
                           Date startDate, Date endDate, double monthlyRent, double securityDeposit,
                           String agreementStatus, String termsSummary, Timestamp createdAt) {
        this.agreementId = agreementId;
        this.tenantId = tenantId;
        this.landlordId = landlordId;
        this.propertyId = propertyId;
        this.roomId = roomId;
        this.startDate = startDate;
        this.endDate = endDate;
        this.monthlyRent = monthlyRent;
        this.securityDeposit = securityDeposit;
        this.agreementStatus = agreementStatus;
        this.termsSummary = termsSummary;
        this.createdAt = createdAt;
    }

    public int getAgreementId() {
        return agreementId;
    }

    public void setAgreementId(int agreementId) {
        this.agreementId = agreementId;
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

    public Date getStartDate() {
        return startDate;
    }

    public void setStartDate(Date startDate) {
        this.startDate = startDate;
    }

    public Date getEndDate() {
        return endDate;
    }

    public void setEndDate(Date endDate) {
        this.endDate = endDate;
    }

    public double getMonthlyRent() {
        return monthlyRent;
    }

    public void setMonthlyRent(double monthlyRent) {
        this.monthlyRent = monthlyRent;
    }

    public double getSecurityDeposit() {
        return securityDeposit;
    }

    public void setSecurityDeposit(double securityDeposit) {
        this.securityDeposit = securityDeposit;
    }

    public String getAgreementStatus() {
        return agreementStatus;
    }

    public void setAgreementStatus(String agreementStatus) {
        this.agreementStatus = agreementStatus;
    }

    public String getTermsSummary() {
        return termsSummary;
    }

    public void setTermsSummary(String termsSummary) {
        this.termsSummary = termsSummary;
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

    public String getLandlordName() {
        return landlordName;
    }

    public void setLandlordName(String landlordName) {
        this.landlordName = landlordName;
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
        return "RentalAgreement{" +
                "agreementId=" + agreementId +
                ", tenantName='" + tenantName + '\'' +
                ", propertyName='" + propertyName + '\'' +
                ", roomNumber='" + roomNumber + '\'' +
                ", startDate=" + startDate +
                ", endDate=" + endDate +
                ", agreementStatus='" + agreementStatus + '\'' +
                '}';
    }
}
