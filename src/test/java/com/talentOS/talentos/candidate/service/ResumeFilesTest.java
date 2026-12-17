package com.talentOS.talentos.candidate.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.talentOS.talentos.candidate.entity.ResumeFormat;
import com.talentOS.talentos.support.TestFiles;

class ResumeFilesTest {

    @TempDir
    Path dir;

    @Test
    void detectsFormatsFromTheBytesNotTheName() throws IOException {
        assertThat(ResumeFiles.detect(write("cv.docx", TestFiles.pdf()))).contains(ResumeFormat.PDF);
        assertThat(ResumeFiles.detect(write("cv.pdf", TestFiles.docx()))).contains(ResumeFormat.DOCX);
    }

    @Test
    void refusesEverythingElse() throws IOException {
        assertThat(ResumeFiles.detect(write("cv.pdf", TestFiles.exe()))).as("renamed executable").isEmpty();
        assertThat(ResumeFiles.detect(write("cv.docx", TestFiles.docm()))).as("macro-enabled Word").isEmpty();
        assertThat(ResumeFiles.detect(write("cv.docx", TestFiles.plainZip()))).as("zip, not Word").isEmpty();
        assertThat(ResumeFiles.detect(write("cv.docx", new byte[] {'P', 'K', 3, 4, 1, 2}))).as("broken zip").isEmpty();
        assertThat(ResumeFiles.detect(write("cv.pdf", "Just text".getBytes(StandardCharsets.UTF_8)))).isEmpty();
        assertThat(ResumeFiles.detect(write("cv.pdf", new byte[] {'%'}))).as("shorter than the magic").isEmpty();
    }

    @Test
    void sha256IsTheStandardHexDigest() throws IOException {
        // Known test vector: SHA-256("abc")
        assertThat(ResumeFiles.sha256(write("abc", "abc".getBytes(StandardCharsets.US_ASCII))))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @ParameterizedTest(name = "\"{0}\" → \"{2}\"")
    @CsvSource(delimiter = '|', value = {
            "Riya Sharma CV.pdf           | PDF  | Riya Sharma CV.pdf",
            "C:\\Users\\riya\\cv.pdf       | PDF  | cv.pdf",
            "../../etc/passwd             | PDF  | passwd.pdf",
            "resume.PDF                   | PDF  | resume.pdf",
            "resume.docx                  | PDF  | resume.pdf",
            "notes.txt                    | DOCX | notes.txt.docx",
            "'   '                        | DOCX | resume.docx"})
    void fileNamesAreMadeSafe(String original, ResumeFormat format, String expected) {
        assertThat(ResumeFiles.safeFileName(original, format)).isEqualTo(expected);
    }

    @Test
    void controlCharactersAreRemovedAndLengthIsBounded() {
        assertThat(ResumeFiles.safeFileName("cv\r\nSet-Cookie: x.pdf", ResumeFormat.PDF)).isEqualTo("cvSet-Cookie: x.pdf");
        assertThat(ResumeFiles.safeFileName("a".repeat(400) + ".pdf", ResumeFormat.PDF)).hasSize(255).endsWith(".pdf");
        assertThat(ResumeFiles.safeFileName(null, ResumeFormat.PDF)).isEqualTo("resume.pdf");
    }

    private Path write(String name, byte[] content) throws IOException {
        return Files.write(dir.resolve(name.replace('/', '_')), content);
    }
}
