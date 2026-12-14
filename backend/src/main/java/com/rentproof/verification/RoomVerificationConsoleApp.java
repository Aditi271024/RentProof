package com.rentproof.verification;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

/**
 * RoomVerificationConsoleApp provides the text-based Console Menu
 * for Room Condition Verification, Photo File Handling, Damage Reporting,
 * Tenant Disputes, and Security Deposit Settlement.
 */
public class RoomVerificationConsoleApp {

    private final RoomVerificationService service;

    public RoomVerificationConsoleApp() {
        this(new RoomVerificationService());
    }

    public RoomVerificationConsoleApp(RoomVerificationService service) {
        this.service = service;
    }

    public static void main(String[] args) {
        RoomVerificationConsoleApp app = new RoomVerificationConsoleApp();
        try (Scanner scanner = new Scanner(System.in)) {
            app.launchMenu(scanner);
        }
        System.out.println("Exited Room Verification Module.");
    }

    /**
     * Interactive menu loop matching the required 9-option specification.
     * Option 9 ("Back") returns cleanly to the caller.
     */
    public void launchMenu(Scanner scanner) {
        int activeRoomId = 1;
        int activeTenantId = 1;
        int activeLandlordId = 1;

        boolean running = true;
        while (running) {
            printMenuHeader(activeRoomId, activeTenantId);
            String choiceStr = promptLine(scanner, "Enter your choice (1-9): ");

            int choice;
            try {
                choice = Integer.parseInt(choiceStr.trim());
            } catch (NumberFormatException e) {
                System.out.println("[Error] Invalid input. Please enter a number from 1 to 9.");
                continue;
            }

            try {
                switch (choice) {
                    case 1:
                        int[] ctx1 = promptContextIds(scanner, activeRoomId, activeTenantId, activeLandlordId);
                        activeRoomId = ctx1[0];
                        activeTenantId = ctx1[1];
                        activeLandlordId = ctx1[2];
                        handleUploadPhoto(scanner, activeRoomId, activeTenantId, activeLandlordId, RoomInspection.TYPE_MOVE_IN);
                        break;
                    case 2:
                        activeRoomId = promptIntWithDefault(scanner, "Enter Room ID", activeRoomId);
                        activeTenantId = promptIntWithDefault(scanner, "Enter Tenant ID", activeTenantId);
                        handleViewInitialPhotos(scanner, activeRoomId, activeTenantId);
                        break;
                    case 3:
                        int[] ctx3 = promptContextIds(scanner, activeRoomId, activeTenantId, activeLandlordId);
                        activeRoomId = ctx3[0];
                        activeTenantId = ctx3[1];
                        activeLandlordId = ctx3[2];
                        handleUploadPhoto(scanner, activeRoomId, activeTenantId, activeLandlordId, RoomInspection.TYPE_MOVE_OUT);
                        break;
                    case 4:
                        activeRoomId = promptIntWithDefault(scanner, "Enter Room ID", activeRoomId);
                        handleViewFinalPhotos(scanner, activeRoomId);
                        break;
                    case 5:
                        int[] ctx5 = promptContextIds(scanner, activeRoomId, activeTenantId, activeLandlordId);
                        activeRoomId = ctx5[0];
                        activeTenantId = ctx5[1];
                        activeLandlordId = ctx5[2];
                        handleEnterDamageDetails(scanner, activeRoomId, activeTenantId, activeLandlordId);
                        break;
                    case 6:
                        activeRoomId = promptIntWithDefault(scanner, "Enter Room ID", activeRoomId);
                        handleViewInspectionReport(activeRoomId);
                        break;
                    case 7:
                        activeRoomId = promptIntWithDefault(scanner, "Enter Room ID", activeRoomId);
                        activeTenantId = promptIntWithDefault(scanner, "Enter Tenant ID", activeTenantId);
                        handleDisputeMenu(scanner, activeRoomId, activeTenantId);
                        break;
                    case 8:
                        activeRoomId = promptIntWithDefault(scanner, "Enter Room ID", activeRoomId);
                        activeTenantId = promptIntWithDefault(scanner, "Enter Tenant ID", activeTenantId);
                        handleDepositSettlementMenu(scanner, activeRoomId, activeTenantId);
                        break;
                    case 9:
                        System.out.println("Returning from Room Verification Menu...");
                        running = false;
                        break;
                    default:
                        System.out.println("[Error] Please select a valid option (1-9).");
                }
            } catch (IllegalArgumentException | IOException e) {
                System.out.println("[Validation / File Error] " + e.getMessage());
            } catch (Exception e) {
                System.out.println("[Unexpected Error] " + e.getMessage());
            }
        }
    }

    private void printMenuHeader(int roomId, int tenantId) {
        System.out.println("\n============================================================");
        System.out.println("      RENTPROOF - ROOM VERIFICATION & DEPOSIT SETTLEMENT    ");
        System.out.println("      Active Context -> Room ID: " + roomId + " | Tenant ID: " + tenantId);
        System.out.println("============================================================");
        System.out.println("1. Upload Initial Room Photo");
        System.out.println("2. View Initial Photos");
        System.out.println("3. Upload Final Room Photo");
        System.out.println("4. View Final Photos");
        System.out.println("5. Enter Damage Details");
        System.out.println("6. View Inspection Report");
        System.out.println("7. Raise/View Dispute");
        System.out.println("8. Security Deposit Settlement");
        System.out.println("9. Back");
        System.out.println("------------------------------------------------------------");
    }

    // -------------------------------------------------------------------------
    // Options 1 & 3: Upload Initial / Final Photo
    // -------------------------------------------------------------------------
    private void handleUploadPhoto(Scanner scanner, int roomId, int tenantId, int landlordId, String type)
            throws IOException {
        System.out.println("\n--- UPLOAD " + (RoomInspection.TYPE_MOVE_IN.equals(type) ? "INITIAL (MOVE-IN)" : "FINAL (MOVE-OUT)") + " PHOTO ---");
        String sourcePath = promptLine(scanner, "Enter full source image file path (jpg/jpeg/png/gif/bmp/webp): ");
        String dateStr = promptLineWithDefault(scanner, "Inspection Date (YYYY-MM-DD)", LocalDate.now().toString());
        String caption = promptLine(scanner, "Photo caption / area (e.g., North Wall, Door Lock): ");

        // Upload & copy WITHOUT deleting original
        InspectionPhoto saved = service.uploadRoomPhoto(
                roomId, tenantId, landlordId, type, sourcePath, dateStr, caption, false);

        System.out.println("[SUCCESS] Photo copied to RentProof repository!");
        System.out.println("  Photo ID    : " + saved.getPhotoId());
        System.out.println("  Stored Path : " + saved.getStoredFilePath());
        System.out.println("  Size (bytes): " + saved.getFileSizeBytes());
        System.out.println("  DB Status   : " + service.getLastDbStatusMessage());

        // Rule E: Never delete original files without explicit user confirmation
        String delChoice = promptLine(scanner,
                "Original file preserved at source. Delete original file? (Type YES to confirm, anything else to keep): ");
        if ("YES".equalsIgnoreCase(delChoice.trim())) {
            File orig = new File(sourcePath.trim().replace("\"", ""));
            boolean deleted = service.getFileManager().deleteOriginalIfConfirmed(orig, true);
            System.out.println(deleted
                    ? "[Info] Original source file deleted as confirmed."
                    : "[Warning] Could not delete original file (it may be locked or already moved).");
        } else {
            System.out.println("[Info] Original file preserved safely.");
        }
    }

    // -------------------------------------------------------------------------
    // Option 2: View Initial Photos & Confirm Condition
    // -------------------------------------------------------------------------
    private void handleViewInitialPhotos(Scanner scanner, int roomId, int tenantId) {
        System.out.println("\n--- INITIAL (MOVE-IN) PHOTOS FOR ROOM #" + roomId + " ---");
        List<InspectionPhoto> photos = service.getPhotosByRoomAndType(roomId, RoomInspection.TYPE_MOVE_IN);
        if (photos.isEmpty()) {
            System.out.println("No Move-In photos uploaded for Room #" + roomId + ".");
            return;
        }

        for (int i = 0; i < photos.size(); i++) {
            InspectionPhoto p = photos.get(i);
            System.out.printf("  %d. [Photo #%d] %s | Date: %s | Caption: %s | Path: %s%n",
                    i + 1, p.getPhotoId(), p.getFileName(), p.getCapturedDate(), p.getCaption(), p.getStoredFilePath());
        }

        String openChoice = promptLine(scanner, "Enter photo number to open in default viewer (or 0 to skip): ");
        int idx = parseIntSafe(openChoice, 0);
        if (idx >= 1 && idx <= photos.size()) {
            System.out.println(service.openPhotoInViewer(photos.get(idx - 1)));
        }

        String confirmChoice = promptLine(scanner, "Tenant Action: Confirm initial room condition? (yes/no): ");
        if ("yes".equalsIgnoreCase(confirmChoice.trim()) || "y".equalsIgnoreCase(confirmChoice.trim())) {
            boolean ok = service.confirmMoveInCondition(roomId, tenantId);
            System.out.println(ok
                    ? "[SUCCESS] Tenant #" + tenantId + " confirmed initial room condition! (" + service.getLastDbStatusMessage() + ")"
                    : "[Notice] Could not confirm move-in inspection (verify tenant ID matches inspection).");
        }
    }

    // -------------------------------------------------------------------------
    // Option 4: View Final Photos (and Compare Initial vs Final)
    // -------------------------------------------------------------------------
    private void handleViewFinalPhotos(Scanner scanner, int roomId) {
        System.out.println("\n--- MOVE-OUT COMPARISON PHOTOS FOR ROOM #" + roomId + " ---");
        List<InspectionPhoto> initialPhotos = service.getPhotosByRoomAndType(roomId, RoomInspection.TYPE_MOVE_IN);
        List<InspectionPhoto> finalPhotos = service.getPhotosByRoomAndType(roomId, RoomInspection.TYPE_MOVE_OUT);

        System.out.println("Initial (MOVE_IN) Photos (" + initialPhotos.size() + "):");
        for (int i = 0; i < initialPhotos.size(); i++) {
            InspectionPhoto p = initialPhotos.get(i);
            System.out.printf("  [I-%d] %s | %s | %s%n", i + 1, p.getCapturedDate(), p.getCaption(), p.getStoredFilePath());
        }

        System.out.println("\nFinal (MOVE_OUT) Photos (" + finalPhotos.size() + "):");
        if (finalPhotos.isEmpty()) {
            System.out.println("  No Move-Out photos uploaded yet for Room #" + roomId + ".");
        } else {
            for (int i = 0; i < finalPhotos.size(); i++) {
                InspectionPhoto p = finalPhotos.get(i);
                System.out.printf("  [F-%d] %s | %s | %s%n", i + 1, p.getCapturedDate(), p.getCaption(), p.getStoredFilePath());
            }
        }

        if (!finalPhotos.isEmpty()) {
            String choice = promptLine(scanner,
                    "Open final photo in default viewer? Enter F-number (1-" + finalPhotos.size()
                    + "), 'ALL' for Initial+Final comparison, or 0 to skip: ");
            if ("ALL".equalsIgnoreCase(choice.trim())) {
                initialPhotos.forEach(p -> System.out.println("  " + service.openPhotoInViewer(p)));
                finalPhotos.forEach(p -> System.out.println("  " + service.openPhotoInViewer(p)));
            } else {
                int idx = parseIntSafe(choice, 0);
                if (idx >= 1 && idx <= finalPhotos.size()) {
                    System.out.println(service.openPhotoInViewer(finalPhotos.get(idx - 1)));
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Option 5: Enter Damage Details (Manual Landlord Entry)
    // -------------------------------------------------------------------------
    private void handleEnterDamageDetails(Scanner scanner, int roomId, int tenantId, int landlordId) {
        System.out.println("\n--- ENTER MANUAL DAMAGE REPORT (ROOM #" + roomId + ") ---");
        String desc = promptLine(scanner, "Damage Description: ");
        String severity = promptLineWithDefault(scanner, "Severity (Minor / Moderate / Major)", "Minor");
        double cost = promptDouble(scanner, "Estimated Repair Cost (Rs.): ");
        String dateStr = promptLineWithDefault(scanner, "Inspection Date (YYYY-MM-DD)", LocalDate.now().toString());
        String details = promptLine(scanner, "Additional Inspection Notes (optional): ");

        DamageReport report = service.recordDamageReport(
                roomId, tenantId, landlordId, desc, cost, dateStr, severity, details);

        System.out.println("[SUCCESS] Damage Report Recorded!");
        System.out.println("  " + report);
        System.out.println("  DB Status: " + service.getLastDbStatusMessage());
    }

    // -------------------------------------------------------------------------
    // Option 6: View Inspection Report
    // -------------------------------------------------------------------------
    private void handleViewInspectionReport(int roomId) throws IOException {
        System.out.println();
        String reportText = service.buildAndSaveInspectionReportText(roomId);
        System.out.println(reportText);
        System.out.println("[Info] Report exported & verified in photos/room_" + roomId + "/");
    }

    // -------------------------------------------------------------------------
    // Option 7: Raise / View Dispute
    // -------------------------------------------------------------------------
    private void handleDisputeMenu(Scanner scanner, int roomId, int tenantId) {
        System.out.println("\n--- TENANT DISPUTE MANAGEMENT (ROOM #" + roomId + ") ---");
        System.out.println("1. View Disputes for Room");
        System.out.println("2. Raise New Dispute (Tenant)");
        System.out.println("3. Update Dispute Status (Landlord)");
        String sub = promptLine(scanner, "Select action (1-3): ");

        switch (sub.trim()) {
            case "1":
                List<TenantDispute> list = service.getDisputesByRoom(roomId);
                if (list.isEmpty()) {
                    System.out.println("No disputes recorded for Room #" + roomId + ".");
                } else {
                    list.forEach(d -> System.out.println("  " + d));
                }
                break;
            case "2":
                List<DamageReport> damages = service.getDamageReportsByRoom(roomId);
                if (damages.isEmpty()) {
                    System.out.println("No damage reports exist for Room #" + roomId + " to dispute.");
                    return;
                }
                damages.forEach(d -> System.out.println("  " + d));
                int damageId = promptIntWithDefault(scanner, "Enter Damage Report ID to dispute", damages.get(0).getDamageId());
                String reason = promptLine(scanner, "Dispute Reason: ");
                double proposedCost = promptDouble(scanner, "Tenant Proposed Fair Cost (Rs., enter 0 if pre-existing damage): ");
                String dateStr = promptLineWithDefault(scanner, "Date Raised (YYYY-MM-DD)", LocalDate.now().toString());
                TenantDispute created = service.raiseDispute(roomId, tenantId, damageId, reason, proposedCost, dateStr);
                System.out.println("[SUCCESS] Dispute raised: " + created);
                break;
            case "3":
                List<TenantDispute> existing = service.getDisputesByRoom(roomId);
                if (existing.isEmpty()) {
                    System.out.println("No disputes found for Room #" + roomId + ".");
                    return;
                }
                existing.forEach(d -> System.out.println("  " + d));
                int dispId = promptIntWithDefault(scanner, "Enter Dispute ID to update", existing.get(0).getDisputeId());
                String newStatus = promptLineWithDefault(
                        scanner, "New Status (Open / Under Review / Resolved / Rejected)", "Resolved");
                String notes = promptLine(scanner, "Resolution Notes: ");
                boolean ok = service.updateDisputeStatus(dispId, newStatus, notes);
                System.out.println(ok ? "[SUCCESS] Dispute status updated." : "[Notice] Dispute ID not found.");
                break;
            default:
                System.out.println("Invalid sub-option.");
        }
    }

    // -------------------------------------------------------------------------
    // Option 8: Security Deposit Settlement
    // -------------------------------------------------------------------------
    private void handleDepositSettlementMenu(Scanner scanner, int roomId, int tenantId) throws IOException {
        System.out.println("\n--- SECURITY DEPOSIT SETTLEMENT (ROOM #" + roomId + ", TENANT #" + tenantId + ") ---");
        System.out.println("1. Calculate & Generate Deposit Settlement (Landlord)");
        System.out.println("2. View Final Deposit Settlement (Tenant)");
        System.out.println("3. Update Refund Status");
        String sub = promptLine(scanner, "Select action (1-3): ");

        switch (sub.trim()) {
            case "1":
                Map<String, Object> dbTenant = service.lookupTenantDepositFromDatabase(tenantId);
                Double depositOverride = null;
                if (dbTenant != null && dbTenant.get("securityDeposit") != null) {
                    System.out.printf("Loaded existing Security Deposit from MySQL: Rs. %.2f (%s)%n",
                            ((Number) dbTenant.get("securityDeposit")).doubleValue(),
                            dbTenant.get("tenantName"));
                } else {
                    double manualDep = promptDouble(scanner,
                            "MySQL offline/tenant deposit not loaded. Enter Tenant Security Deposit Held (Rs.): ");
                    depositOverride = manualDep;
                }

                double extraDed = promptDouble(scanner, "Other Deductions (unpaid utilities/keys, Rs., 0 if none): ");
                String extraReason = extraDed > 0 ? promptLine(scanner, "Reason for additional deduction: ") : "";
                String status = promptLineWithDefault(scanner, "Initial Refund Status (Pending / Approved / Refunded)", "Approved");
                String dateStr = promptLineWithDefault(scanner, "Settlement Date (YYYY-MM-DD)", LocalDate.now().toString());

                DepositSettlement settlement = service.calculateAndSaveDepositSettlement(
                        tenantId, roomId, depositOverride, extraDed, extraReason, status, dateStr);
                System.out.println();
                System.out.println(service.formatSettlementSummary(settlement));
                System.out.println("DB Status: " + service.getLastDbStatusMessage());
                break;
            case "2":
                List<DepositSettlement> settlements = service.getSettlementsByTenantOrRoom(tenantId, roomId);
                if (settlements.isEmpty()) {
                    System.out.println("No deposit settlements calculated yet for Tenant #" + tenantId + " / Room #" + roomId + ".");
                } else {
                    for (DepositSettlement s : settlements) {
                        System.out.println(service.formatSettlementSummary(s));
                    }
                }
                break;
            case "3":
                List<DepositSettlement> existing = service.getSettlementsByTenantOrRoom(tenantId, roomId);
                if (existing.isEmpty()) {
                    System.out.println("No settlement records found to update.");
                    return;
                }
                existing.forEach(s -> System.out.println("  " + s));
                int sId = promptIntWithDefault(scanner, "Enter Settlement ID", existing.get(0).getSettlementId());
                String newRefundStatus = promptLineWithDefault(
                        scanner, "New Refund Status (Pending / On Hold (Disputed) / Approved / Refunded)", "Refunded");
                boolean updated = service.updateSettlementRefundStatus(sId, newRefundStatus);
                System.out.println(updated ? "[SUCCESS] Refund status updated." : "[Notice] Settlement ID not found.");
                break;
            default:
                System.out.println("Invalid sub-option.");
        }
    }

    // -------------------------------------------------------------------------
    // Input Helpers
    // -------------------------------------------------------------------------
    private int[] promptContextIds(Scanner scanner, int defaultRoom, int defaultTenant, int defaultLandlord) {
        int roomId = promptIntWithDefault(scanner, "Room ID", defaultRoom);
        int tenantId = promptIntWithDefault(scanner, "Tenant ID", defaultTenant);
        int landlordId = promptIntWithDefault(scanner, "Landlord ID", defaultLandlord);
        return new int[]{roomId, tenantId, landlordId};
    }

    private String promptLine(Scanner scanner, String prompt) {
        System.out.print(prompt);
        return scanner.hasNextLine() ? scanner.nextLine() : "";
    }

    private String promptLineWithDefault(Scanner scanner, String label, String defaultValue) {
        System.out.print(label + " [" + defaultValue + "]: ");
        String input = scanner.hasNextLine() ? scanner.nextLine().trim() : "";
        return input.isEmpty() ? defaultValue : input;
    }

    private int promptIntWithDefault(Scanner scanner, String label, int defaultValue) {
        System.out.print(label + " [" + defaultValue + "]: ");
        String input = scanner.hasNextLine() ? scanner.nextLine().trim() : "";
        if (input.isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(input);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(label + " must be an integer.");
        }
    }

    private double promptDouble(Scanner scanner, String prompt) {
        System.out.print(prompt);
        String input = scanner.hasNextLine() ? scanner.nextLine().trim() : "";
        try {
            return Double.parseDouble(input);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Expected a valid numeric amount.");
        }
    }

    private int parseIntSafe(String text, int fallback) {
        try {
            return Integer.parseInt(text.trim());
        } catch (Exception e) {
            return fallback;
        }
    }
}
