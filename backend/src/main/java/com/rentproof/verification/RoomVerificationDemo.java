package com.rentproof.verification;

import com.rentproof.database.DBConnection;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;

/**
 * RoomVerificationDemo - Automated End-to-End Verification & Testing Suite
 * Tests:
 * 1. Physical File Handling (validation, missing/invalid extension rejection,
 *    FileInputStream/FileOutputStream copying into organized photos/ dir, non-deletion of originals).
 * 2. Move-In Room Verification & Tenant Confirmation.
 * 3. Move-Out Room Verification & Comparison Photo Retrieval + Desktop Viewer check.
 * 4. Manual Damage Reporting & FileWriter/FileReader Inspection Report persistence.
 * 5. Tenant Dispute Raising & Status Lifecycle (Open -> Resolved).
 * 6. Security Deposit Settlement Calculations (Hold when disputed, Refund after resolution).
 * 7. Database Connectivity Status check using DBConnection.
 */
public class RoomVerificationDemo {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("=================================================================");
        System.out.println("  RENTPROOF - ROOM VERIFICATION & DEPOSIT SETTLEMENT TEST SUITE  ");
        System.out.println("=================================================================\n");

        File testTempDir = new File("target/test-verification-inputs");
        File testPhotosDir = new File("photos");
        if (!testTempDir.exists()) {
            testTempDir.mkdirs();
        }

        PhotoFileManager fileManager = new PhotoFileManager(testPhotosDir.getPath());
        RoomVerificationService service = new RoomVerificationService(new RoomVerificationDAO(), fileManager);

        try {
            // Prepare sample valid image fixtures & invalid text fixture
            File moveInOrig = createDummyImageFile(new File(testTempDir, "room101_movein_wall.jpg"), new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01, 0x02});
            File moveOutOrig = createDummyImageFile(new File(testTempDir, "room101_moveout_wall.png"), new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x01, 0x02});
            File invalidExe = createDummyImageFile(new File(testTempDir, "script.exe"), new byte[]{0x4D, 0x5A, 0x00});

            // -----------------------------------------------------------------
            // TEST 1: File Validation (Missing, Empty, Bad Extension)
            // -----------------------------------------------------------------
            System.out.println("--- 1. FILE VALIDATION & COPY PROTECTION TESTS ---");
            assertThrowsIllegalArg("Missing file path rejected",
                    () -> fileManager.validateImageFile("nonexistent_dir/ghost.jpg"));
            assertThrowsIllegalArg("Invalid extension (.exe) rejected",
                    () -> fileManager.validateImageFile(invalidExe.getAbsolutePath()));

            boolean deletedUnconfirmed = fileManager.deleteOriginalIfConfirmed(moveInOrig, false);
            assertTrue("Original file preserved when confirmation=false", !deletedUnconfirmed && moveInOrig.exists());

            // -----------------------------------------------------------------
            // TEST 2: Move-In Photo Upload & Tenant Confirmation
            // -----------------------------------------------------------------
            System.out.println("\n--- 2. MOVE-IN VERIFICATION & TENANT CONFIRMATION ---");
            InspectionPhoto moveInPhoto = service.uploadRoomPhoto(
                    101, 1, 1, RoomInspection.TYPE_MOVE_IN,
                    moveInOrig.getAbsolutePath(), "2026-08-01", "Clean newly painted north wall", false);

            File copiedMoveIn = new File(moveInPhoto.getStoredFilePath());
            assertTrue("Move-In photo copied into photos/ folder",
                    copiedMoveIn.exists() && copiedMoveIn.length() == moveInOrig.length());
            assertTrue("Original Move-In photo untouched after copy", moveInOrig.exists());

            boolean confirmed = service.confirmMoveInCondition(101, 1);
            assertTrue("Tenant confirmed initial Move-In condition", confirmed);

            // -----------------------------------------------------------------
            // TEST 3: Move-Out Photo Upload, Comparison & Desktop Viewer Check
            // -----------------------------------------------------------------
            System.out.println("\n--- 3. MOVE-OUT VERIFICATION & COMPARISON ---");
            InspectionPhoto moveOutPhoto = service.uploadRoomPhoto(
                    101, 1, 1, RoomInspection.TYPE_MOVE_OUT,
                    moveOutOrig.getAbsolutePath(), "2026-12-14", "Scratches and hole near AC socket", false);

            File copiedMoveOut = new File(moveOutPhoto.getStoredFilePath());
            assertTrue("Move-Out photo copied into photos/ folder",
                    copiedMoveOut.exists() && copiedMoveOut.length() == moveOutOrig.length());

            List<InspectionPhoto> comparison = service.getComparisonPhotosForRoom(101);
            assertTrue("Comparison retrieved both Move-In and Move-Out photos (count >= 2)", comparison.size() >= 2);

            String viewerStatus = service.openPhotoInViewer(moveOutPhoto);
            assertTrue("Desktop viewer handler executed cleanly without crash", viewerStatus != null && !viewerStatus.isEmpty());
            System.out.println("  [Desktop API Output] " + viewerStatus);

            // -----------------------------------------------------------------
            // TEST 4: Manual Damage Reporting & FileWriter/FileReader Report
            // -----------------------------------------------------------------
            System.out.println("\n--- 4. DAMAGE REPORTING & TEXT REPORT PERSISTENCE ---");
            assertThrowsIllegalArg("Negative repair cost rejected",
                    () -> service.recordDamageReport(101, 1, 1, "Broken glass", -250.0, "2026-12-14", "Minor", ""));
            assertThrowsIllegalArg("Impossible date (2026-02-31) rejected",
                    () -> service.recordDamageReport(101, 1, 1, "Broken glass", 500.0, "2026-02-31", "Minor", ""));

            DamageReport dmg1 = service.recordDamageReport(
                    101, 1, 1, "Wall plaster damage near AC outlet", 2500.00, "2026-12-14",
                    DamageReport.SEVERITY_MODERATE, "Requires putty, sanding and repainting.");
            DamageReport dmg2 = service.recordDamageReport(
                    101, 1, 1, "Broken bathroom mirror latch", 800.00, "2026-12-14",
                    DamageReport.SEVERITY_MINOR, "Hardware replacement required.");

            assertTrue("Damage reports recorded", dmg1.getDamageId() > 0 && dmg2.getDamageId() > 0);

            String reportText = service.buildAndSaveInspectionReportText(101);
            assertTrue("Inspection report exported via FileWriter and verified via FileReader",
                    reportText.contains("Wall plaster damage near AC outlet")
                    && reportText.contains("TOTAL ESTIMATED REPAIR COST: Rs. 3300.00"));

            // -----------------------------------------------------------------
            // TEST 5: Tenant Dispute Lifecycle
            // -----------------------------------------------------------------
            System.out.println("\n--- 5. TENANT DISPUTE LIFECYCLE ---");
            TenantDispute dispute = service.raiseDispute(
                    101, 1, dmg1.getDamageId(),
                    "Crack existed prior to move-in as visible in corner of initial photo; fair cost should be Rs. 1000.",
                    1000.00, "2026-12-14");
            assertTrue("Dispute created in Open status", TenantDispute.STATUS_OPEN.equals(dispute.getDisputeStatus()));

            // Settlement while dispute is Open must automatically hold refund
            DepositSettlement heldSettlement = service.calculateAndSaveDepositSettlement(
                    1, 101, 17000.00, 200.00, "Pending key replacement",
                    DepositSettlement.REFUND_APPROVED, "2026-12-14");
            assertTrue("Settlement automatically held while dispute is Open",
                    DepositSettlement.REFUND_ON_HOLD.equals(heldSettlement.getRefundStatus()));

            // Resolve dispute at Rs. 1000.00 and re-calculate final settlement
            boolean disputeResolved = service.updateDisputeStatus(
                    dispute.getDisputeId(), TenantDispute.STATUS_RESOLVED,
                    "Reviewed move-in photo; landlord agreed to Rs. 1000 shared repair.");
            assertTrue("Dispute transitioned to Resolved", disputeResolved);

            // -----------------------------------------------------------------
            // TEST 6: Final Security Deposit Settlement Calculation
            // -----------------------------------------------------------------
            System.out.println("\n--- 6. SECURITY DEPOSIT SETTLEMENT CALCULATION ---");
            DepositSettlement finalSettlement = service.calculateAndSaveDepositSettlement(
                    1, 101, 17000.00, 200.00, "Key replacement",
                    DepositSettlement.REFUND_APPROVED, "2026-12-14");

            // Expected deductions: dmg1 adjusted (1000) + dmg2 (800) + key (200) = 2000; Refund = 17000 - 2000 = 15000
            assertTrue("Damage deduction equals Rs. 1800.00 (1000 adjusted + 800)",
                    Math.abs(finalSettlement.getDamageDeductionAmount() - 1800.00) < 0.01);
            assertTrue("Total deduction equals Rs. 2000.00",
                    Math.abs(finalSettlement.getTotalDeductionAmount() - 2000.00) < 0.01);
            assertTrue("Net refund equals Rs. 15000.00",
                    Math.abs(finalSettlement.getRefundAmount() - 15000.00) < 0.01);
            assertTrue("Refund status set to Approved after dispute resolution",
                    DepositSettlement.REFUND_APPROVED.equals(finalSettlement.getRefundStatus()));

            boolean markedRefunded = service.updateSettlementRefundStatus(
                    finalSettlement.getSettlementId(), DepositSettlement.REFUND_COMPLETED);
            assertTrue("Refund status updated to Refunded", markedRefunded);

            System.out.println("\n" + service.formatSettlementSummary(finalSettlement));

            // -----------------------------------------------------------------
            // TEST 7: MySQL Database Connectivity Check
            // -----------------------------------------------------------------
            System.out.println("--- 7. DATABASE CONNECTIVITY CHECK ---");
            boolean dbReachable = DBConnection.testConnection();
            System.out.println("Database URL        : " + DBConnection.getUrl());
            System.out.println("MySQL Connection    : " + (dbReachable ? "CONNECTED" : "OFFLINE / UNREACHABLE"));
            System.out.println("Last Service Status : " + service.getLastDbStatusMessage());

        } catch (IOException e) {
            System.err.println("[FATAL IO ERROR] " + e.getMessage());
            failed++;
        }

        System.out.println("\n=================================================================");
        System.out.println(String.format("  TEST SUMMARY: PASSED = %d | FAILED = %d", passed, failed));
        System.out.println("=================================================================");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static File createDummyImageFile(File file, byte[] headerBytes) throws IOException {
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(headerBytes);
            fos.flush();
        }
        return file;
    }

    private static void assertTrue(String label, boolean condition) {
        if (condition) {
            System.out.println("  [PASS] " + label);
            passed++;
        } else {
            System.err.println("  [FAIL] " + label);
            failed++;
        }
    }

    @FunctionalInterface
    interface ThrowingAction {
        void run() throws Exception;
    }

    private static void assertThrowsIllegalArg(String label, ThrowingAction action) {
        try {
            action.run();
            System.err.println("  [FAIL] Expected IllegalArgumentException for: " + label);
            failed++;
        } catch (IllegalArgumentException expected) {
            System.out.println("  [PASS] " + label + " -> Caught: " + expected.getMessage());
            passed++;
        } catch (Exception other) {
            System.err.println("  [FAIL] Unexpected exception type for: " + label + " -> " + other);
            failed++;
        }
    }
}
