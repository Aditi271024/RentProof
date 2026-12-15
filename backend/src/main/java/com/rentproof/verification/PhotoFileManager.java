package com.rentproof.verification;

import java.awt.Desktop;
import java.awt.GraphicsEnvironment;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * PhotoFileManager handles physical image file validation, safe stream-based copying
 * into the RentProof 'photos' directory, opening photos via the Desktop API,
 * and reading/writing text inspection/settlement logs using FileReader/FileWriter.
 */
public class PhotoFileManager {

    public static final String DEFAULT_PHOTOS_ROOT = "photos";
    public static final List<String> ALLOWED_EXTENSIONS = Arrays.asList(
            "jpg", "jpeg", "png", "gif", "bmp", "webp"
    );
    private static final int BUFFER_SIZE = 8192;

    private final File photosRootDir;

    public PhotoFileManager() {
        this(DEFAULT_PHOTOS_ROOT);
    }

    public PhotoFileManager(String photosRootPath) {
        this.photosRootDir = new File(photosRootPath);
        ensureDirectoryExists(this.photosRootDir);
    }

    /**
     * Ensures the base photos directory exists.
     */
    public final void ensureDirectoryExists(File directory) {
        if (directory != null && !directory.exists()) {
            boolean created = directory.mkdirs();
            if (!created && !directory.exists()) {
                throw new IllegalStateException("Unable to create photos directory: " + directory.getAbsolutePath());
            }
        }
    }

    /**
     * Validates that the source path points to an existing, readable, non-empty image file
     * with an allowed extension.
     */
    public File validateImageFile(String sourcePath) {
        if (sourcePath == null || sourcePath.trim().isEmpty()) {
            throw new IllegalArgumentException("Image file path cannot be empty.");
        }

        // Strip accidental surrounding quotes when paths are pasted into console
        String cleanedPath = sourcePath.trim();
        if ((cleanedPath.startsWith("\"") && cleanedPath.endsWith("\""))
                || (cleanedPath.startsWith("'") && cleanedPath.endsWith("'"))) {
            cleanedPath = cleanedPath.substring(1, cleanedPath.length() - 1).trim();
        }

        if (cleanedPath.isEmpty()) {
            throw new IllegalArgumentException("Image file path is invalid.");
        }

        File sourceFile = new File(cleanedPath);
        if (!sourceFile.exists()) {
            throw new IllegalArgumentException("File does not exist at path: " + sourceFile.getAbsolutePath());
        }
        if (!sourceFile.isFile()) {
            throw new IllegalArgumentException("Path points to a directory, not an image file: " + sourceFile.getAbsolutePath());
        }
        if (!sourceFile.canRead()) {
            throw new IllegalArgumentException("Image file cannot be read (check permissions): " + sourceFile.getAbsolutePath());
        }
        if (sourceFile.length() <= 0) {
            throw new IllegalArgumentException("Image file is empty (0 bytes): " + sourceFile.getName());
        }

        String ext = extractExtension(sourceFile.getName());
        boolean allowed = ALLOWED_EXTENSIONS.stream()
                .anyMatch(validExt -> validExt.equalsIgnoreCase(ext));
        if (!allowed) {
            throw new IllegalArgumentException(
                    "Unsupported file extension '." + ext + "'. Allowed formats: " + ALLOWED_EXTENSIONS);
        }

        return sourceFile;
    }

    /**
     * Copies a validated source image into photos/room_<roomId>/inspection_<inspectionId>_<type>/
     * using FileInputStream and FileOutputStream. Never modifies or deletes the original file.
     *
     * @return destination File inside RentProof's photos folder
     */
    public File copyPhotoToStore(String sourcePath, int roomId, int inspectionId, String inspectionType)
            throws IOException {
        if (roomId <= 0) {
            throw new IllegalArgumentException("Valid room ID (> 0) is required to store photo.");
        }

        File sourceFile = validateImageFile(sourcePath);

        String safeType = (inspectionType != null && !inspectionType.trim().isEmpty())
                ? inspectionType.trim().toLowerCase(Locale.ROOT)
                : "general";
        String folderSegment = inspectionId > 0
                ? String.format("inspection_%d_%s", inspectionId, safeType)
                : safeType;

        File targetDir = new File(photosRootDir, "room_" + roomId + File.separator + folderSegment);
        ensureDirectoryExists(targetDir);

        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss_SSS").format(new Date());
        String cleanOriginalName = sanitizeFileName(sourceFile.getName());
        String destFileName = timestamp + "_" + cleanOriginalName;
        File destFile = new File(targetDir, destFileName);

        try (FileInputStream fis = new FileInputStream(sourceFile);
             FileOutputStream fos = new FileOutputStream(destFile)) {

            byte[] buffer = new byte[BUFFER_SIZE];
            int bytesRead;
            while ((bytesRead = fis.read(buffer)) != -1) {
                fos.write(buffer, 0, bytesRead);
            }
            fos.flush();
        }

        return destFile;
    }

    /**
     * Deletes an original source file ONLY if the user explicitly confirmed deletion.
     * Enforces Requirement E: "Never delete original files without user confirmation."
     */
    public boolean deleteOriginalIfConfirmed(File originalFile, boolean userConfirmed) {
        if (!userConfirmed) {
            return false;
        }
        if (originalFile != null && originalFile.exists() && originalFile.isFile()) {
            return originalFile.delete();
        }
        return false;
    }

    /**
     * Opens a stored photo using the OS default image viewer via Java Desktop API.
     * Does NOT render images directly inside the console.
     *
     * @return status message describing the viewer launch or graceful fallback
     */
    public String openPhotoWithDesktopViewer(String storedFilePath) {
        if (storedFilePath == null || storedFilePath.trim().isEmpty()) {
            throw new IllegalArgumentException("Stored photo path is empty.");
        }

        File photoFile = new File(storedFilePath);
        if (!photoFile.exists() || !photoFile.isFile()) {
            throw new IllegalArgumentException("Stored photo file is missing at: " + photoFile.getAbsolutePath());
        }

        if (GraphicsEnvironment.isHeadless()) {
            return "Headless environment detected: cannot launch GUI viewer. Photo verified at: "
                    + photoFile.getAbsolutePath();
        }

        if (!Desktop.isDesktopSupported()) {
            return "Java Desktop API is not supported on this platform. Open manually: "
                    + photoFile.getAbsolutePath();
        }

        Desktop desktop = Desktop.getDesktop();
        if (!desktop.isSupported(Desktop.Action.OPEN)) {
            return "Desktop OPEN action is not supported. Open manually: " + photoFile.getAbsolutePath();
        }

        try {
            desktop.open(photoFile);
            return "Opened in system default image viewer: " + photoFile.getAbsolutePath();
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            return "Could not launch external viewer (" + e.getMessage() + "). File path: "
                    + photoFile.getAbsolutePath();
        }
    }

    /**
     * Exports a formatted text report/log into the room's verification folder using FileWriter.
     */
    public File writeTextReport(int roomId, String fileName, String content) throws IOException {
        File roomDir = new File(photosRootDir, "room_" + roomId);
        ensureDirectoryExists(roomDir);

        File reportFile = new File(roomDir, sanitizeFileName(fileName));
        try (FileWriter fw = new FileWriter(reportFile);
             BufferedWriter bw = new BufferedWriter(fw)) {
            bw.write(content != null ? content : "");
            bw.flush();
        }
        return reportFile;
    }

    /**
     * Reads a previously exported text report using FileReader.
     */
    public String readTextReport(File reportFile) throws IOException {
        if (reportFile == null || !reportFile.exists() || !reportFile.isFile()) {
            throw new IllegalArgumentException("Report file not found: " + (reportFile != null ? reportFile.getPath() : "null"));
        }

        StringBuilder sb = new StringBuilder();
        try (FileReader fr = new FileReader(reportFile);
             BufferedReader br = new BufferedReader(fr)) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append(System.lineSeparator());
            }
        }
        return sb.toString();
    }

    public File getPhotosRootDir() {
        return photosRootDir;
    }

    private String extractExtension(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
    }

    private String sanitizeFileName(String fileName) {
        return fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
