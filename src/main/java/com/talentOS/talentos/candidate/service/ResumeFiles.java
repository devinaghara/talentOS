package com.talentOS.talentos.candidate.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

import com.talentOS.talentos.candidate.entity.CandidateResume;
import com.talentOS.talentos.candidate.entity.ResumeFormat;

/**
 * Looks at the uploaded BYTES. The file name ("cv.pdf") and the client's Content-Type header are both chosen by the
 * client and prove nothing: an executable renamed to .pdf keeps its executable bytes.
 */
final class ResumeFiles {

    private static final byte[] PDF_MAGIC = "%PDF-".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private static final byte[] ZIP_MAGIC = {'P', 'K', 3, 4};

    private ResumeFiles() {
    }

    /**
     * PDF: starts with "%PDF-". DOCX: a ZIP container holding the Word main part. Read through ZipFile, which only
     * parses the central directory (the table of contents at the end) and never decompresses anything, so a
     * "zip bomb" costs nothing here. Macro-enabled documents (.docm renamed to .docx) carry word/vbaProject.bin
     * and are refused.
     */
    static Optional<ResumeFormat> detect(Path file) {
        byte[] head = readHead(file, 8);
        if (startsWith(head, PDF_MAGIC)) {
            return Optional.of(ResumeFormat.PDF);
        }
        if (startsWith(head, ZIP_MAGIC)) {
            try (ZipFile zip = new ZipFile(file.toFile())) {
                boolean isWordDocument = zip.getEntry("[Content_Types].xml") != null
                        && zip.getEntry("word/document.xml") != null;
                boolean hasMacros = zip.getEntry("word/vbaProject.bin") != null;
                return isWordDocument && !hasMacros ? Optional.of(ResumeFormat.DOCX) : Optional.empty();
            } catch (ZipException ex) {
                return Optional.empty(); // starts like a ZIP but is not a valid one
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        }
        return Optional.empty();
    }

    static String sha256(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            for (int read; (read = in.read(buffer)) != -1; ) {
                digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex); // every JVM must ship SHA-256
        }
    }

    /**
     * The uploader's name, made safe to store and to send back in a Content-Disposition header: no directories
     * ("C:\\Users\\x\\cv.pdf" from old browsers, "../../cv.pdf"), no control characters (header injection),
     * bounded length, and the extension that matches the detected format.
     */
    static String safeFileName(String original, ResumeFormat format) {
        String name = original == null ? "" : original;
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
        name = name.replaceAll("\\p{Cntrl}", "").strip();
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf") || lower.endsWith(".docx")) {
            name = name.substring(0, name.lastIndexOf('.'));
        }
        if (name.isBlank()) {
            name = "resume";
        }
        int maxBase = CandidateResume.FILE_NAME_MAX_LENGTH - format.extension().length();
        return (name.length() > maxBase ? name.substring(0, maxBase) : name) + format.extension();
    }

    private static byte[] readHead(Path file, int length) {
        try (InputStream in = Files.newInputStream(file)) {
            return in.readNBytes(length);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        return data.length >= prefix.length && Arrays.equals(data, 0, prefix.length, prefix, 0, prefix.length);
    }
}
