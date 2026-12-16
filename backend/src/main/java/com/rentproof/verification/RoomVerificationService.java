package com.rentproof.verification;

import com.rentproof.util.DisplayIdFormatter;

import java.io.File;
import java.io.IOException;
import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * RoomVerificationService orchestrates:
 * A. Move-In Room Verification & Tenant Confirmation
 * B. Move-Out Room Verification & Desktop Photo Viewing
 * C. Manual Damage Reporting & Inspection Report Generation
 * D. Tenant Disputes & Status Lifecycle
 * E. Security Deposit Settlement Calculations & Refund Tracking
 *
 * Uses Collections, Lambdas & Streams, File Handling (via PhotoFileManager),
 * and JDBC PreparedStatements (via RoomVerificationDAO).
 */
public class RoomVerificationService {

    private static final DateTimeFormatter STRICT_DATE_FORMAT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT);

    private static final List<String> VALID_SEVERITIES = Arrays.asList("Minor", "Moderate", "Major");
    private static final List<String> VALID_DISPUTE_STATUSES = Arrays.asList(
            TenantDispute.STATUS_OPEN,
            TenantDispute.STATUS_UNDER_REVIEW,
            TenantDispute.STATUS_RESOLVED,
            TenantDispute.STATUS_REJECTED
    );
    private static final List<String> VALID_REFUND_STATUSES = Arrays.asList(
            DepositSettlement.REFUND_PENDING,
            DepositSettlement.REFUND_ON_HOLD,
            DepositSettlement.REFUND_APPROVED,
            DepositSettlement.REFUND_COMPLETED
    );

    private final RoomVerificationDAO dao;
    private final PhotoFileManager fileManager;

    // Local session fallback store (used transparently only if MySQL is unreachable
    // or Aditi has not yet applied the verification tables to the schema)
    private final List<RoomInspection> sessionInspections = new ArrayList<>();
    private final List<InspectionPhoto> sessionPhotos = new ArrayList<>();
    private final List<DamageReport> sessionDamageReports = new ArrayList<>();
    private final List<TenantDispute> sessionDisputes = new ArrayList<>();
    private final List<DepositSettlement> sessionSettlements = new ArrayList<>();

    private final AtomicInteger seqInspection = new AtomicInteger(1);
    private final AtomicInteger seqPhoto = new AtomicInteger(1);
    private final AtomicInteger seqDamage = new AtomicInteger(1);
    private final AtomicInteger seqDispute = new AtomicInteger(1);
    private final AtomicInteger seqSettlement = new AtomicInteger(1);

    private boolean lastOperationPersistedToDb = false;
    private String lastDbStatusMessage = "Not yet queried.";

    public RoomVerificationService() {
        this(new RoomVerificationDAO(), new PhotoFileManager());
    }

    public RoomVerificationService(RoomVerificationDAO dao, PhotoFileManager fileManager) {
        this.dao = dao;
        this.fileManager = fileManager;
    }

    public PhotoFileManager getFileManager() {
        return fileManager;
    }

    public boolean isLastOperationPersistedToDb() {
        return lastOperationPersistedToDb;
    }

    public String getLastDbStatusMessage() {
        return lastDbStatusMessage;
    }

    // =========================================================================
    // A & B. MOVE-IN AND MOVE-OUT PHOTO UPLOAD & VIEWING
    // =========================================================================

    /**
     * Uploads an initial (MOVE_IN) or final (MOVE_OUT) room photo:
     * 1. Validates inputs and source image file.
     * 2. Ensures an inspection record exists for (roomId, inspectionType).
     * 3. Copies the image into RentProof's organized photos/ folder via FileInputStream/FileOutputStream.
     * 4. Saves metadata via JDBC PreparedStatement (or local session fallback if DB unavailable).
     * 5. Leaves original file untouched unless confirmDeleteOriginal == true.
     */
    public InspectionPhoto uploadRoomPhoto(int roomId, int tenantId, int landlordId,
                                           String inspectionType, String sourceImagePath,
                                           String dateStr, String caption,
                                           boolean confirmDeleteOriginal) throws IOException {
        if (roomId <= 0) {
            throw new IllegalArgumentException("Room ID must be greater than zero.");
        }
        String normalizedType = normalizeInspectionType(inspectionType);
        Date parsedDate = parseStrictSqlDate(dateStr, "Inspection date");

        // Validate image before creating inspection record
        File sourceFile = fileManager.validateImageFile(sourceImagePath);

        // Find or create inspection record for this room and phase
        RoomInspection inspection = findOrCreateInspection(roomId, tenantId, landlordId, normalizedType, parsedDate, caption);

        // Copy image file into photos/room_<roomId>/inspection_<id>_<type>/
        File copiedFile = fileManager.copyPhotoToStore(
                sourceFile.getAbsolutePath(), roomId, inspection.getInspectionId(), normalizedType);

        InspectionPhoto photo = new InspectionPhoto(
                inspection.getInspectionId(),
                roomId,
                normalizedType,
                copiedFile.getName(),
                copiedFile.getPath(),
                sourceFile.getName(),
                copiedFile.length(),
                parsedDate,
                (caption != null && !caption.trim().isEmpty()) ? caption.trim() : normalizedType + " Photo"
        );

        try {
            int generatedId = dao.insertInspectionPhoto(photo);
            photo.setPhotoId(generatedId);
            lastOperationPersistedToDb = true;
            lastDbStatusMessage = "Photo metadata saved to MySQL table inspection_photos.";
        } catch (SQLException e) {
            photo.setPhotoId(seqPhoto.getAndIncrement());
            sessionPhotos.add(photo);
            lastOperationPersistedToDb = false;
            lastDbStatusMessage = "Local session fallback (MySQL/table unavailable: " + e.getMessage() + ")";
        }

        // Never delete original files without explicit user confirmation
        if (confirmDeleteOriginal) {
            fileManager.deleteOriginalIfConfirmed(sourceFile, true);
        }

        return photo;
    }

    /**
     * Retrieves all photos for a specific room and inspection type ("MOVE_IN" or "MOVE_OUT").
     */
    public List<InspectionPhoto> getPhotosByRoomAndType(int roomId, String inspectionType) {
        if (roomId <= 0) {
            throw new IllegalArgumentException("Room ID must be greater than zero.");
        }
        String normalizedType = normalizeInspectionType(inspectionType);

        try {
            List<InspectionPhoto> dbPhotos = dao.getPhotosByRoomAndType(roomId, normalizedType);
            lastOperationPersistedToDb = true;
            lastDbStatusMessage = "Photos loaded from MySQL.";
            return dbPhotos;
        } catch (SQLException e) {
            lastOperationPersistedToDb = false;
            lastDbStatusMessage = "Local session fallback (MySQL/table unavailable: " + e.getMessage() + ")";
            return sessionPhotos.stream()
                    .filter(p -> p.getRoomId() == roomId && normalizedType.equalsIgnoreCase(p.getInspectionType()))
                    .sorted(Comparator.comparingInt(InspectionPhoto::getPhotoId))
                    .collect(Collectors.toList());
        }
    }

    /**
     * Retrieves BOTH initial (MOVE_IN) and final (MOVE_OUT) photos for the same room.
     */
    public List<InspectionPhoto> getComparisonPhotosForRoom(int roomId) {
        if (roomId <= 0) {
            throw new IllegalArgumentException("Room ID must be greater than zero.");
        }
        try {
            List<InspectionPhoto> all = dao.getAllPhotosByRoom(roomId);
            lastOperationPersistedToDb = true;
            lastDbStatusMessage = "Comparison photos loaded from MySQL.";
            return all;
        } catch (SQLException e) {
            lastOperationPersistedToDb = false;
            lastDbStatusMessage = "Local session fallback (MySQL/table unavailable: " + e.getMessage() + ")";
            return sessionPhotos.stream()
                    .filter(p -> p.getRoomId() == roomId)
                    .sorted(Comparator.comparing(InspectionPhoto::getInspectionType)
                            .thenComparingInt(InspectionPhoto::getPhotoId))
                    .collect(Collectors.toList());
        }
    }

    /**
     * Opens a specific photo using the computer's default image viewer via Java Desktop API.
     */
    public String openPhotoInViewer(InspectionPhoto photo) {
        if (photo == null) {
            throw new IllegalArgumentException("No photo record selected.");
        }
        return fileManager.openPhotoWithDesktopViewer(photo.getStoredFilePath());
    }

    /**
     * Allows tenant to confirm initial (MOVE_IN) room condition.
     */
    public boolean confirmMoveInCondition(int roomId, int tenantId) {
        if (roomId <= 0 || tenantId <= 0) {
            throw new IllegalArgumentException("Valid Room ID and Tenant ID are required to confirm move-in condition.");
        }

        try {
            RoomInspection inspection = dao.getLatestInspection(roomId, RoomInspection.TYPE_MOVE_IN);
            if (inspection == null) {
                throw new IllegalArgumentException("No Move-In inspection exists yet for Room ID " + roomId + ".");
            }
            boolean confirmed = dao.confirmInitialCondition(inspection.getInspectionId(), tenantId);
            lastOperationPersistedToDb = true;
            lastDbStatusMessage = "Move-In confirmation recorded in MySQL.";
            return confirmed;
        } catch (SQLException e) {
            lastOperationPersistedToDb = false;
            lastDbStatusMessage = "Local session fallback (MySQL/table unavailable: " + e.getMessage() + ")";
            RoomInspection target = sessionInspections.stream()
                    .filter(ri -> ri.getRoomId() == roomId && RoomInspection.TYPE_MOVE_IN.equalsIgnoreCase(ri.getInspectionType()))
                    .reduce((first, second) -> second)
                    .orElse(null);
            if (target == null) {
                throw new IllegalArgumentException("No Move-In inspection found for Room ID " + roomId + ".");
            }
            target.setTenantConfirmed(true);
            target.setTenantConfirmedAt(new java.sql.Timestamp(System.currentTimeMillis()));
            return true;
        }
    }

    public List<RoomInspection> getInspectionsByRoom(int roomId) {
        if (roomId <= 0) {
            throw new IllegalArgumentException("Room ID must be greater than zero.");
        }
        try {
            List<RoomInspection> list = dao.getInspectionsByRoom(roomId);
            lastOperationPersistedToDb = true;
            lastDbStatusMessage = "Inspections loaded from MySQL.";
            return list;
        } catch (SQLException e) {
            lastOperationPersistedToDb = false;
            lastDbStatusMessage = "Local session fallback (MySQL/table unavailable: " + e.getMessage() + ")";
            return sessionInspections.stream()
                    .filter(ri -> ri.getRoomId() == roomId)
                    .collect(Collectors.toList());
        }
    }

    // =========================================================================
    // C. MANUAL DAMAGE REPORTING & REPORT FILE EXPORT
    // =========================================================================

    /**
     * Records a manual damage entry by the landlord (NO AI detection).
     */
    public DamageReport recordDamageReport(int roomId, int tenantId, int landlordId,
                                           String description, double estimatedCost,
                                           String dateStr, String severity, String reportDetails) {
        if (roomId <= 0) {
            throw new IllegalArgumentException("Valid Room ID (> 0) is required.");
        }
        if (description == null || description.trim().length() < 3) {
            throw new IllegalArgumentException("Damage description must be at least 3 characters long.");
        }
        if (!Double.isFinite(estimatedCost) || estimatedCost < 0 || estimatedCost > 99999999.99) {
            throw new IllegalArgumentException("Estimated repair cost must be a non-negative valid amount.");
        }

        Date parsedDate = parseStrictSqlDate(dateStr, "Inspection date");
        String normalizedSeverity = normalizeFromAllowed(severity, VALID_SEVERITIES, DamageReport.SEVERITY_MINOR, "Severity");

        RoomInspection moveOutInspection = findOrCreateInspection(
                roomId, tenantId, landlordId, RoomInspection.TYPE_MOVE_OUT, parsedDate,
                "Move-out inspection for damage evaluation");

        DamageReport report = new DamageReport(
                moveOutInspection.getInspectionId(),
                roomId,
                tenantId,
                description.trim(),
                estimatedCost,
                parsedDate,
                normalizedSeverity,
                reportDetails != null ? reportDetails.trim() : ""
        );

        try {
            int generatedId = dao.insertDamageReport(report);
            report.setDamageId(generatedId);
            lastOperationPersistedToDb = true;
            lastDbStatusMessage = "Damage report saved to MySQL.";
        } catch (SQLException e) {
            report.setDamageId(seqDamage.getAndIncrement());
            sessionDamageReports.add(report);
            lastOperationPersistedToDb = false;
            lastDbStatusMessage = "Local session fallback (MySQL/table unavailable: " + e.getMessage() + ")";
        }

        return report;
    }

    public List<DamageReport> getDamageReportsByRoom(int roomId) {
        if (roomId <= 0) {
            throw new IllegalArgumentException("Room ID must be greater than zero.");
        }
        try {
            List<DamageReport> list = dao.getDamageReportsByRoom(roomId);
            lastOperationPersistedToDb = true;
            lastDbStatusMessage = "Damage reports loaded from MySQL.";
            return list;
        } catch (SQLException e) {
            lastOperationPersistedToDb = false;
            lastDbStatusMessage = "Local session fallback (MySQL/table unavailable: " + e.getMessage() + ")";
            return sessionDamageReports.stream()
                    .filter(d -> d.getRoomId() == roomId)
                    .sorted(Comparator.comparingInt(DamageReport::getDamageId).reversed())
                    .collect(Collectors.toList());
        }
    }

    /**
     * Generates a formatted text inspection report combining Move-In status, Move-Out photos,
     * Damage items, and Tenant Disputes, saves it via FileWriter, and reads back via FileReader.
     */
    public String buildAndSaveInspectionReportText(int roomId) throws IOException {
        List<RoomInspection> inspections = getInspectionsByRoom(roomId);
        List<InspectionPhoto> initialPhotos = getPhotosByRoomAndType(roomId, RoomInspection.TYPE_MOVE_IN);
        List<InspectionPhoto> finalPhotos = getPhotosByRoomAndType(roomId, RoomInspection.TYPE_MOVE_OUT);
        List<DamageReport> damages = getDamageReportsByRoom(roomId);
        List<TenantDispute> disputes = getDisputesByRoom(roomId);

        double totalRepairCost = damages.stream()
                .mapToDouble(DamageReport::getEstimatedRepairCost)
                .sum();

        long activeDisputeCount = disputes.stream()
                .filter(TenantDispute::isActiveDispute)
                .count();

        StringBuilder sb = new StringBuilder();
        sb.append("===============================================================\n");
        sb.append("             RENTPROOF ROOM CONDITION INSPECTION REPORT\n");
        sb.append("===============================================================\n");
        sb.append("Room ID              : ").append(DisplayIdFormatter.formatRoomId(roomId)).append("\n");
        sb.append("Generated On         : ").append(LocalDate.now()).append("\n");
        sb.append("Move-In Photos Count : ").append(initialPhotos.size()).append("\n");
        sb.append("Move-Out Photos Count: ").append(finalPhotos.size()).append("\n");

        boolean moveInConfirmed = inspections.stream()
                .filter(ri -> RoomInspection.TYPE_MOVE_IN.equalsIgnoreCase(ri.getInspectionType()))
                .anyMatch(RoomInspection::isTenantConfirmed);
        sb.append("Move-In Confirmed    : ").append(moveInConfirmed ? "YES (By Tenant)" : "PENDING").append("\n\n");

        sb.append("--- RECORDED PHOTOS ---\n");
        if (initialPhotos.isEmpty() && finalPhotos.isEmpty()) {
            sb.append("  No photos recorded yet.\n");
        } else {
            initialPhotos.forEach(p -> sb.append("  [MOVE_IN ] ")
                    .append(DisplayIdFormatter.formatPhotoId(p.getPhotoId()))
                    .append(" (").append(DisplayIdFormatter.formatInspectionId(p.getInspectionId())).append(")")
                    .append(" | ").append(p.getCapturedDate())
                    .append(" | ").append(p.getStoredFilePath()).append("\n"));
            finalPhotos.forEach(p -> sb.append("  [MOVE_OUT] ")
                    .append(DisplayIdFormatter.formatPhotoId(p.getPhotoId()))
                    .append(" (").append(DisplayIdFormatter.formatInspectionId(p.getInspectionId())).append(")")
                    .append(" | ").append(p.getCapturedDate())
                    .append(" | ").append(p.getStoredFilePath()).append("\n"));
        }

        sb.append("\n--- DAMAGE ITEMS (MANUAL LANDLORD ASSESSMENT) ---\n");
        if (damages.isEmpty()) {
            sb.append("  No damages reported.\n");
        } else {
            for (DamageReport d : damages) {
                sb.append(String.format("  [%s] Date: %s | Severity: %-8s | Est. Cost: Rs. %.2f%n",
                        DisplayIdFormatter.formatDamageReportId(d.getDamageId()),
                        d.getInspectionDate(), d.getSeverity(), d.getEstimatedRepairCost()));
                sb.append("    Description: ").append(d.getDamageDescription()).append("\n");
                if (d.getReportDetails() != null && !d.getReportDetails().isEmpty()) {
                    sb.append("    Details    : ").append(d.getReportDetails()).append("\n");
                }
            }
        }
        sb.append(String.format("TOTAL ESTIMATED REPAIR COST: Rs. %.2f%n", totalRepairCost));

        sb.append("\n--- TENANT DISPUTES (Active: ").append(activeDisputeCount).append(") ---\n");
        if (disputes.isEmpty()) {
            sb.append("  No disputes raised.\n");
        } else {
            for (TenantDispute disp : disputes) {
                sb.append(String.format("  [%s] Damage %s | Status: %-12s | Raised: %s%n",
                        DisplayIdFormatter.formatDisputeId(disp.getDisputeId()),
                        DisplayIdFormatter.formatDamageReportId(disp.getDamageId()),
                        disp.getDisputeStatus(), disp.getRaisedDate()));
                sb.append("    Reason     : ").append(disp.getDisputeReason()).append("\n");
                if (disp.getResolutionNotes() != null && !disp.getResolutionNotes().isEmpty()) {
                    sb.append("    Resolution : ").append(disp.getResolutionNotes()).append("\n");
                }
            }
        }
        sb.append("===============================================================\n");

        File exportedFile = fileManager.writeTextReport(roomId, "inspection_report_room_" + roomId + ".txt", sb.toString());
        // Verify and return contents via FileReader as part of report persistence audit
        return fileManager.readTextReport(exportedFile);
    }

    // =========================================================================
    // C (PART 2). TENANT DISPUTES
    // =========================================================================

    public TenantDispute raiseDispute(int roomId, int tenantId, int damageId,
                                      String reason, double proposedCostAdjustment, String raisedDateStr) {
        if (roomId <= 0 || tenantId <= 0) {
            throw new IllegalArgumentException("Valid Room ID and Tenant ID are required.");
        }
        if (damageId <= 0) {
            throw new IllegalArgumentException("Valid Damage Report ID is required to raise a dispute.");
        }
        if (reason == null || reason.trim().length() < 5) {
            throw new IllegalArgumentException("Dispute reason must be at least 5 characters long.");
        }
        if (!Double.isFinite(proposedCostAdjustment) || proposedCostAdjustment < 0) {
            throw new IllegalArgumentException("Proposed cost adjustment cannot be negative.");
        }

        Date parsedDate = parseStrictSqlDate(raisedDateStr, "Dispute date");

        DamageReport matchedDamage = getDamageReportsByRoom(roomId).stream()
                .filter(d -> d.getDamageId() == damageId)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Damage Report #" + damageId + " not found for Room ID " + roomId + "."));

        TenantDispute dispute = new TenantDispute(
                damageId,
                matchedDamage.getInspectionId(),
                roomId,
                tenantId,
                reason.trim(),
                proposedCostAdjustment,
                parsedDate
        );

        try {
            int generatedId = dao.insertDispute(dispute);
            dispute.setDisputeId(generatedId);
            lastOperationPersistedToDb = true;
            lastDbStatusMessage = "Dispute registered in MySQL.";
        } catch (SQLException e) {
            dispute.setDisputeId(seqDispute.getAndIncrement());
            sessionDisputes.add(dispute);
            lastOperationPersistedToDb = false;
            lastDbStatusMessage = "Local session fallback (MySQL/table unavailable: " + e.getMessage() + ")";
        }
        return dispute;
    }

    public boolean updateDisputeStatus(int disputeId, String newStatus, String resolutionNotes) {
        if (disputeId <= 0) {
            throw new IllegalArgumentException("Valid Dispute ID is required.");
        }
        String normalizedStatus = normalizeFromAllowed(newStatus, VALID_DISPUTE_STATUSES, null, "Dispute status");

        try {
            boolean updated = dao.updateDisputeStatus(disputeId, normalizedStatus, resolutionNotes);
            lastOperationPersistedToDb = true;
            lastDbStatusMessage = "Dispute status updated in MySQL.";
            return updated;
        } catch (SQLException e) {
            lastOperationPersistedToDb = false;
            lastDbStatusMessage = "Local session fallback (MySQL/table unavailable: " + e.getMessage() + ")";
            TenantDispute match = sessionDisputes.stream()
                    .filter(d -> d.getDisputeId() == disputeId)
                    .findFirst()
                    .orElse(null);
            if (match == null) {
                return false;
            }
            match.setDisputeStatus(normalizedStatus);
            match.setResolutionNotes(resolutionNotes);
            if (TenantDispute.STATUS_RESOLVED.equalsIgnoreCase(normalizedStatus)
                    || TenantDispute.STATUS_REJECTED.equalsIgnoreCase(normalizedStatus)) {
                match.setResolvedDate(Date.valueOf(LocalDate.now()));
            }
            return true;
        }
    }

    public List<TenantDispute> getDisputesByRoom(int roomId) {
        if (roomId <= 0) {
            throw new IllegalArgumentException("Room ID must be greater than zero.");
        }
        try {
            List<TenantDispute> list = dao.getDisputesByRoom(roomId);
            lastOperationPersistedToDb = true;
            lastDbStatusMessage = "Disputes loaded from MySQL.";
            return list;
        } catch (SQLException e) {
            lastOperationPersistedToDb = false;
            lastDbStatusMessage = "Local session fallback (MySQL/table unavailable: " + e.getMessage() + ")";
            return sessionDisputes.stream()
                    .filter(d -> d.getRoomId() == roomId)
                    .sorted(Comparator.comparingInt(TenantDispute::getDisputeId).reversed())
                    .collect(Collectors.toList());
        }
    }

    // =========================================================================
    // D. SECURITY DEPOSIT SETTLEMENT
    // =========================================================================

    /**
     * Looks up existing security_deposit from Shweta's 'tenants' table via JDBC.
     * Returns null if DB is unavailable or tenant does not exist.
     */
    public Map<String, Object> lookupTenantDepositFromDatabase(int tenantId) {
        if (tenantId <= 0) {
            return null;
        }
        try {
            return dao.getTenantDepositContext(tenantId);
        } catch (SQLException e) {
            return null;
        }
    }

    /**
     * Calculates and stores final security deposit settlement:
     * - Pulls existing tenant deposit from DB when available (or uses provided deposit if offline).
     * - Sums damage deductions from DamageReports using Java Streams (adjusted if a dispute was Resolved).
     * - Checks for Open/Under Review disputes; automatically flags status 'On Hold (Disputed)' if unresolved disputes exist.
     * - Computes refund amount and saves via JDBC (or local session fallback) + exports settlement summary via FileWriter.
     */
    public DepositSettlement calculateAndSaveDepositSettlement(int tenantId, int roomId,
                                                               Double manualDepositOverride,
                                                               double additionalDeductions,
                                                               String additionalReason,
                                                               String requestedRefundStatus,
                                                               String settlementDateStr) throws IOException {
        if (tenantId <= 0 || roomId <= 0) {
            throw new IllegalArgumentException("Valid Tenant ID and Room ID are required for settlement.");
        }
        if (!Double.isFinite(additionalDeductions) || additionalDeductions < 0) {
            throw new IllegalArgumentException("Additional deductions cannot be negative.");
        }

        Date parsedDate = parseStrictSqlDate(settlementDateStr, "Settlement date");

        // 1. Resolve security deposit from existing 'tenants' table if available
        double securityDeposit = -1.0;
        String tenantName = "Tenant #" + tenantId;
        String roomNumber = String.valueOf(roomId);

        Map<String, Object> tenantCtx = lookupTenantDepositFromDatabase(tenantId);
        if (tenantCtx != null) {
            Object depObj = tenantCtx.get("securityDeposit");
            if (depObj instanceof Number) {
                securityDeposit = ((Number) depObj).doubleValue();
            }
            if (tenantCtx.get("tenantName") != null) {
                tenantName = String.valueOf(tenantCtx.get("tenantName"));
            }
            if (tenantCtx.get("roomNumber") != null) {
                roomNumber = String.valueOf(tenantCtx.get("roomNumber"));
            }
        }

        if (manualDepositOverride != null && manualDepositOverride >= 0) {
            securityDeposit = manualDepositOverride;
        } else if (securityDeposit < 0) {
            throw new IllegalArgumentException(
                    "Tenant security deposit could not be read from MySQL. Please enter the deposit amount.");
        }

        // 2. Calculate proposed damage deductions from DamageReports + Dispute adjustments
        List<DamageReport> damages = getDamageReportsByRoom(roomId);
        List<TenantDispute> disputes = getDisputesByRoom(roomId);

        double damageDeduction = 0.0;
        List<String> reasonParts = new ArrayList<>();

        for (DamageReport d : damages) {
            double costForItem = d.getEstimatedRepairCost();
            // If a dispute on this damage was Resolved, apply proposedCostAdjustment if provided
            TenantDispute resolvedDispute = disputes.stream()
                    .filter(disp -> disp.getDamageId() == d.getDamageId()
                            && TenantDispute.STATUS_RESOLVED.equalsIgnoreCase(disp.getDisputeStatus()))
                    .findFirst()
                    .orElse(null);
            if (resolvedDispute != null) {
                costForItem = resolvedDispute.getProposedCostAdjustment();
                reasonParts.add(String.format("%s (Dispute-adjusted: Rs. %.2f)", d.getDamageDescription(), costForItem));
            } else {
                reasonParts.add(String.format("%s (Rs. %.2f)", d.getDamageDescription(), costForItem));
            }
            damageDeduction += costForItem;
        }

        if (additionalDeductions > 0) {
            String extraLabel = (additionalReason != null && !additionalReason.trim().isEmpty())
                    ? additionalReason.trim() : "Other pending charges";
            reasonParts.add(String.format("%s (Rs. %.2f)", extraLabel, additionalDeductions));
        }

        String deductionReason = reasonParts.isEmpty()
                ? "No damage or other deductions"
                : reasonParts.stream().collect(Collectors.joining("; "));

        // 3. Check for unresolved disputes
        boolean hasActiveDisputes = disputes.stream().anyMatch(TenantDispute::isActiveDispute);
        String finalRefundStatus;
        if (hasActiveDisputes) {
            finalRefundStatus = DepositSettlement.REFUND_ON_HOLD;
        } else {
            finalRefundStatus = normalizeFromAllowed(
                    requestedRefundStatus, VALID_REFUND_STATUSES, DepositSettlement.REFUND_PENDING, "Refund status");
        }

        List<RoomInspection> inspections = getInspectionsByRoom(roomId);
        int latestInspectionId = inspections.stream()
                .filter(ri -> RoomInspection.TYPE_MOVE_OUT.equalsIgnoreCase(ri.getInspectionType()))
                .mapToInt(RoomInspection::getInspectionId)
                .findFirst()
                .orElse(0);

        String details = String.format(
                "Tenant: %s | Room: %s | Damages evaluated: %d | Unresolved disputes: %s",
                tenantName, roomNumber, damages.size(), hasActiveDisputes ? "YES" : "NO");

        DepositSettlement settlement = new DepositSettlement(
                tenantId,
                roomId,
                latestInspectionId,
                securityDeposit,
                damageDeduction,
                additionalDeductions,
                deductionReason,
                details,
                finalRefundStatus,
                parsedDate
        );
        settlement.setTenantName(tenantName);
        settlement.setRoomNumber(roomNumber);

        try {
            int generatedId = dao.insertDepositSettlement(settlement);
            settlement.setSettlementId(generatedId);
            lastOperationPersistedToDb = true;
            lastDbStatusMessage = "Deposit settlement saved to MySQL.";
        } catch (SQLException e) {
            settlement.setSettlementId(seqSettlement.getAndIncrement());
            sessionSettlements.add(settlement);
            lastOperationPersistedToDb = false;
            lastDbStatusMessage = "Local session fallback (MySQL/table unavailable: " + e.getMessage() + ")";
        }

        // Write settlement receipt text file via FileWriter
        String receiptText = formatSettlementSummary(settlement);
        fileManager.writeTextReport(roomId, "deposit_settlement_tenant_" + tenantId + ".txt", receiptText);

        return settlement;
    }

    public boolean updateSettlementRefundStatus(int settlementId, String newRefundStatus) {
        if (settlementId <= 0) {
            throw new IllegalArgumentException("Valid Settlement ID is required.");
        }
        String normalized = normalizeFromAllowed(newRefundStatus, VALID_REFUND_STATUSES, null, "Refund status");

        try {
            boolean updated = dao.updateSettlementRefundStatus(settlementId, normalized);
            lastOperationPersistedToDb = true;
            lastDbStatusMessage = "Refund status updated in MySQL.";
            return updated;
        } catch (SQLException e) {
            lastOperationPersistedToDb = false;
            lastDbStatusMessage = "Local session fallback (MySQL/table unavailable: " + e.getMessage() + ")";
            DepositSettlement target = sessionSettlements.stream()
                    .filter(s -> s.getSettlementId() == settlementId)
                    .findFirst()
                    .orElse(null);
            if (target == null) {
                return false;
            }
            target.setRefundStatus(normalized);
            return true;
        }
    }

    public List<DepositSettlement> getSettlementsByTenantOrRoom(int tenantId, int roomId) {
        try {
            List<DepositSettlement> list = dao.getSettlementsByTenantOrRoom(tenantId, roomId);
            lastOperationPersistedToDb = true;
            lastDbStatusMessage = "Settlements loaded from MySQL.";
            return list;
        } catch (SQLException e) {
            lastOperationPersistedToDb = false;
            lastDbStatusMessage = "Local session fallback (MySQL/table unavailable: " + e.getMessage() + ")";
            return sessionSettlements.stream()
                    .filter(s -> (tenantId > 0 && s.getTenantId() == tenantId)
                              || (roomId > 0 && s.getRoomId() == roomId))
                    .sorted(Comparator.comparingInt(DepositSettlement::getSettlementId).reversed())
                    .collect(Collectors.toList());
        }
    }

    public String formatSettlementSummary(DepositSettlement s) {
        StringBuilder sb = new StringBuilder();
        sb.append("===============================================================\n");
        sb.append("            RENTPROOF SECURITY DEPOSIT SETTLEMENT\n");
        sb.append("===============================================================\n");
        sb.append("Settlement ID     : ").append(DisplayIdFormatter.formatDepositSettlementId(s.getSettlementId())).append("\n");
        sb.append("Tenant            : ").append(s.getTenantName() != null ? s.getTenantName() : DisplayIdFormatter.formatTenantId(s.getTenantId()))
          .append(" (").append(DisplayIdFormatter.formatTenantId(s.getTenantId())).append(")\n");
        sb.append("Room              : ").append(s.getRoomNumber() != null ? s.getRoomNumber() : DisplayIdFormatter.formatRoomId(s.getRoomId()))
          .append(" (").append(DisplayIdFormatter.formatRoomId(s.getRoomId())).append(")\n");
        sb.append("Settlement Date   : ").append(s.getSettlementDate()).append("\n");
        sb.append("---------------------------------------------------------------\n");
        sb.append(String.format("Security Deposit Held : Rs. %10.2f%n", s.getSecurityDepositAmount()));
        sb.append(String.format("Damage Deductions     : Rs. %10.2f%n", s.getDamageDeductionAmount()));
        sb.append(String.format("Additional Deductions : Rs. %10.2f%n", s.getAdditionalDeductionAmount()));
        sb.append(String.format("Total Deductions      : Rs. %10.2f%n", s.getTotalDeductionAmount()));
        sb.append(String.format("Net Refund Amount     : Rs. %10.2f%n", s.getRefundAmount()));
        if (s.getBalanceDueFromTenant() > 0) {
            sb.append(String.format("Balance Due By Tenant : Rs. %10.2f%n", s.getBalanceDueFromTenant()));
        }
        sb.append("---------------------------------------------------------------\n");
        sb.append("Deduction Reason  : ").append(s.getDeductionReason()).append("\n");
        sb.append("Settlement Details: ").append(s.getSettlementDetails()).append("\n");
        sb.append("Refund Status     : ").append(s.getRefundStatus()).append("\n");
        sb.append("===============================================================\n");
        return sb.toString();
    }

    // =========================================================================
    // INTERNAL HELPERS
    // =========================================================================

    private RoomInspection findOrCreateInspection(int roomId, int tenantId, int landlordId,
                                                  String type, Date date, String remarks) {
        try {
            RoomInspection existing = dao.getLatestInspection(roomId, type);
            if (existing != null) {
                return existing;
            }
            RoomInspection created = new RoomInspection(roomId, tenantId, landlordId, type, date, remarks);
            int id = dao.insertInspection(created);
            created.setInspectionId(id);
            return created;
        } catch (SQLException e) {
            RoomInspection localExisting = sessionInspections.stream()
                    .filter(ri -> ri.getRoomId() == roomId && type.equalsIgnoreCase(ri.getInspectionType()))
                    .reduce((first, second) -> second)
                    .orElse(null);
            if (localExisting != null) {
                return localExisting;
            }
            RoomInspection created = new RoomInspection(roomId, tenantId, landlordId, type, date, remarks);
            created.setInspectionId(seqInspection.getAndIncrement());
            sessionInspections.add(created);
            return created;
        }
    }

    private String normalizeInspectionType(String type) {
        if (type == null || type.trim().isEmpty()) {
            throw new IllegalArgumentException("Inspection type is required (MOVE_IN or MOVE_OUT).");
        }
        String t = type.trim().toUpperCase().replace("-", "_").replace(" ", "_");
        if (RoomInspection.TYPE_MOVE_IN.equals(t) || "INITIAL".equals(t)) {
            return RoomInspection.TYPE_MOVE_IN;
        }
        if (RoomInspection.TYPE_MOVE_OUT.equals(t) || "FINAL".equals(t)) {
            return RoomInspection.TYPE_MOVE_OUT;
        }
        throw new IllegalArgumentException("Invalid inspection type '" + type + "'. Must be MOVE_IN or MOVE_OUT.");
    }

    private Date parseStrictSqlDate(String dateStr, String fieldLabel) {
        if (dateStr == null || dateStr.trim().isEmpty()) {
            return Date.valueOf(LocalDate.now());
        }
        try {
            LocalDate localDate = LocalDate.parse(dateStr.trim(), STRICT_DATE_FORMAT);
            if (localDate.getYear() < 2000 || localDate.getYear() > 2099) {
                throw new IllegalArgumentException(fieldLabel + " year must be between 2000 and 2099.");
            }
            return Date.valueOf(localDate);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(fieldLabel + " must be a valid calendar date in YYYY-MM-DD format.");
        }
    }

    private String normalizeFromAllowed(String input, List<String> allowed, String defaultVal, String fieldLabel) {
        if (input == null || input.trim().isEmpty()) {
            if (defaultVal != null) {
                return defaultVal;
            }
            throw new IllegalArgumentException(fieldLabel + " is required. Allowed values: " + allowed);
        }
        String trimmed = input.trim();
        return allowed.stream()
                .filter(v -> v.equalsIgnoreCase(trimmed))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Invalid " + fieldLabel + " '" + input + "'. Allowed values: " + allowed));
    }
}
