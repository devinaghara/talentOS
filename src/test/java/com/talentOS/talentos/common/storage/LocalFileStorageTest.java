package com.talentOS.talentos.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LocalFileStorageTest {

    @TempDir
    Path root;

    @TempDir
    Path uploads;

    @Test
    void storeLoadDelete() throws IOException {
        LocalFileStorage storage = new LocalFileStorage(new StorageProperties(root));
        Path source = Files.writeString(uploads.resolve("in.tmp"), "hello");

        String key = storage.store("resumes/org-1", source);

        assertThat(key).matches("resumes/org-1/[0-9a-f-]{36}");
        assertThat(storage.load(key).getContentAsString(StandardCharsets.UTF_8)).isEqualTo("hello");
        assertThat(Files.exists(source)).as("the source is copied, not moved").isTrue();
        try (var files = Files.walk(root)) {
            assertThat(files.map(Path::toString)).noneMatch(name -> name.endsWith(".part"));
        }

        storage.delete(key);
        assertThatThrownBy(() -> storage.load(key)).isInstanceOf(StoredFileNotFoundException.class);
        storage.delete(key); // idempotent
    }

    @Test
    void keysAreUnique() throws IOException {
        LocalFileStorage storage = new LocalFileStorage(new StorageProperties(root));
        Path source = Files.writeString(uploads.resolve("in.tmp"), "x");
        assertThat(storage.store("ns", source)).isNotEqualTo(storage.store("ns", source));
    }

    @ParameterizedTest
    @ValueSource(strings = {"../outside", "resumes/../../outside", "/etc/passwd", "C:/Windows/win.ini",
            "resumes\\..\\x", "Resumes/UPPER", "", "a//b", "a/./b"})
    void refusesAnythingThatIsNotAPlainKey(String key) {
        LocalFileStorage storage = new LocalFileStorage(new StorageProperties(root));
        assertThatThrownBy(() -> storage.load(key)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.delete(key)).isInstanceOf(IllegalArgumentException.class);
    }
}
