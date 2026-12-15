package com.rentproof.verification;

import java.sql.Date;
import java.sql.Timestamp;

/**
 * InspectionPhoto entity storing metadata and copied local path for Move-In and Move-Out photos.
 * Mapped to proposed table: inspection_photos.
 */
public class InspectionPhoto {

    private int photoId;
    private int inspectionId;
    private int roomId;
    private String inspectionType; // "MOVE_IN" or "MOVE_OUT"
    private String fileName;
    private String storedFilePath;
    private String originalFileName;
    private long fileSizeBytes;
    private Date capturedDate;
    private String caption;
    private Timestamp uploadedAt;

    public InspectionPhoto() {
    }

    public InspectionPhoto(int inspectionId, int roomId, String inspectionType, String fileName,
                           String storedFilePath, String originalFileName, long fileSizeBytes,
                           Date capturedDate, String caption) {
        this.inspectionId = inspectionId;
        this.roomId = roomId;
        this.inspectionType = inspectionType;
        this.fileName = fileName;
        this.storedFilePath = storedFilePath;
        this.originalFileName = originalFileName;
        this.fileSizeBytes = fileSizeBytes;
        this.capturedDate = capturedDate;
        this.caption = caption;
    }

    public int getPhotoId() {
        return photoId;
    }

    public void setPhotoId(int photoId) {
        this.photoId = photoId;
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

    public String getInspectionType() {
        return inspectionType;
    }

    public void setInspectionType(String inspectionType) {
        this.inspectionType = inspectionType;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public String getStoredFilePath() {
        return storedFilePath;
    }

    public void setStoredFilePath(String storedFilePath) {
        this.storedFilePath = storedFilePath;
    }

    public String getOriginalFileName() {
        return originalFileName;
    }

    public void setOriginalFileName(String originalFileName) {
        this.originalFileName = originalFileName;
    }

    public long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public void setFileSizeBytes(long fileSizeBytes) {
        this.fileSizeBytes = fileSizeBytes;
    }

    public Date getCapturedDate() {
        return capturedDate;
    }

    public void setCapturedDate(Date capturedDate) {
        this.capturedDate = capturedDate;
    }

    public String getCaption() {
        return caption;
    }

    public void setCaption(String caption) {
        this.caption = caption;
    }

    public Timestamp getUploadedAt() {
        return uploadedAt;
    }

    public void setUploadedAt(Timestamp uploadedAt) {
        this.uploadedAt = uploadedAt;
    }

    @Override
    public String toString() {
        return "InspectionPhoto{" +
                "photoId=" + photoId +
                ", inspectionId=" + inspectionId +
                ", roomId=" + roomId +
                ", type='" + inspectionType + '\'' +
                ", file='" + fileName + '\'' +
                ", path='" + storedFilePath + '\'' +
                ", date=" + capturedDate +
                '}';
    }
}
