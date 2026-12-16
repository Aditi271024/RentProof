package com.rentproof.verification;

import com.rentproof.util.DisplayIdFormatter;

import java.sql.Date;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * RoomInspection entity representing a Move-In or Move-Out room verification record.
 * Mapped to proposed table: room_inspections (managed by Aditi in MySQL).
 */
public class RoomInspection {

    public static final String TYPE_MOVE_IN = "MOVE_IN";
    public static final String TYPE_MOVE_OUT = "MOVE_OUT";

    private int inspectionId;
    private int roomId;
    private int tenantId;
    private int landlordId;
    private String inspectionType; // "MOVE_IN" or "MOVE_OUT"
    private Date inspectionDate;
    private boolean tenantConfirmed;
    private Timestamp tenantConfirmedAt;
    private String overallRemarks;
    private Timestamp createdAt;

    // Display fields from joins
    private String roomNumber;
    private String tenantName;
    private String propertyName;

    private List<InspectionPhoto> photos = new ArrayList<>();

    public RoomInspection() {
    }

    public RoomInspection(int roomId, int tenantId, int landlordId, String inspectionType,
                          Date inspectionDate, String overallRemarks) {
        this.roomId = roomId;
        this.tenantId = tenantId;
        this.landlordId = landlordId;
        this.inspectionType = inspectionType;
        this.inspectionDate = inspectionDate;
        this.overallRemarks = overallRemarks;
        this.tenantConfirmed = false;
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

    public int getLandlordId() {
        return landlordId;
    }

    public void setLandlordId(int landlordId) {
        this.landlordId = landlordId;
    }

    public String getInspectionType() {
        return inspectionType;
    }

    public void setInspectionType(String inspectionType) {
        this.inspectionType = inspectionType;
    }

    public Date getInspectionDate() {
        return inspectionDate;
    }

    public void setInspectionDate(Date inspectionDate) {
        this.inspectionDate = inspectionDate;
    }

    public boolean isTenantConfirmed() {
        return tenantConfirmed;
    }

    public void setTenantConfirmed(boolean tenantConfirmed) {
        this.tenantConfirmed = tenantConfirmed;
    }

    public Timestamp getTenantConfirmedAt() {
        return tenantConfirmedAt;
    }

    public void setTenantConfirmedAt(Timestamp tenantConfirmedAt) {
        this.tenantConfirmedAt = tenantConfirmedAt;
    }

    public String getOverallRemarks() {
        return overallRemarks;
    }

    public void setOverallRemarks(String overallRemarks) {
        this.overallRemarks = overallRemarks;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    public String getRoomNumber() {
        return roomNumber;
    }

    public void setRoomNumber(String roomNumber) {
        this.roomNumber = roomNumber;
    }

    public String getTenantName() {
        return tenantName;
    }

    public void setTenantName(String tenantName) {
        this.tenantName = tenantName;
    }

    public String getPropertyName() {
        return propertyName;
    }

    public void setPropertyName(String propertyName) {
        this.propertyName = propertyName;
    }

    public List<InspectionPhoto> getPhotos() {
        return photos;
    }

    public void setPhotos(List<InspectionPhoto> photos) {
        this.photos = (photos != null) ? photos : new ArrayList<>();
    }

    @Override
    public String toString() {
        return "RoomInspection["
                + DisplayIdFormatter.formatInspectionId(inspectionId)
                + ", Room=" + DisplayIdFormatter.formatRoomId(roomId)
                + ", Tenant=" + DisplayIdFormatter.formatTenantId(tenantId)
                + ", Type=" + inspectionType
                + ", Date=" + inspectionDate
                + ", Confirmed=" + tenantConfirmed
                + ", Photos=" + photos.size()
                + "]";
    }
}
