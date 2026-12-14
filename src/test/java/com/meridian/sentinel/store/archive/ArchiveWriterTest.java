package com.meridian.sentinel.store.archive;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ArchiveWriterTest {
    @TempDir
    Path tempDirectory;

    @Test
    void archivesVerbatimBytesAndReusesIdenticalRetry() throws Exception {
        ArchiveWriter writer = new ArchiveWriter(tempDirectory.resolve("archive").toString());
        byte[] bytes = "{\"record\":1,\"text\":\"é\"}".getBytes(StandardCharsets.UTF_8);

        ArchiveWriter.ArchivedRecord first = writer.archive("sentinel.feed.sign", LocalDate.of(2026, 11, 2),
                "MESSAGE-1", 0, new ByteArrayInputStream(bytes));
        ArchiveWriter.ArchivedRecord retry = writer.archive("sentinel.feed.sign", LocalDate.of(2026, 11, 2),
                "MESSAGE-1", 0, new ByteArrayInputStream(bytes));

        assertEquals(first.path(), retry.path());
        assertEquals(first.sha256(), retry.sha256());
        assertArrayEquals(bytes, Files.readAllBytes(first.path()));
        assertEquals(64, first.sha256().length());
    }

    @Test
    void rejectsDifferentBytesAtSameTargetWithoutDeletingExistingFile() throws Exception {
        Path root = tempDirectory.resolve("collision");
        ArchiveWriter writer = new ArchiveWriter(root.toString());
        writer.archive("sentinel.feed.alert", LocalDate.of(2026, 11, 3), "MESSAGE-2", 1,
                new ByteArrayInputStream("first".getBytes(StandardCharsets.UTF_8)));

        ArchiveWriter.ArchiveCollisionException exception = assertThrows(
                ArchiveWriter.ArchiveCollisionException.class, () -> writer.archive(
                        "sentinel.feed.alert", LocalDate.of(2026, 11, 3), "MESSAGE-2", 1,
                        new ByteArrayInputStream("second".getBytes(StandardCharsets.UTF_8))));

        assertTrue(exception.getMessage().contains("different bytes"));
        assertEquals("first", Files.readString(root.resolve("sentinel.feed.alert").resolve("2026").resolve("11")
                .resolve("MESSAGE-2_rec1.json"), StandardCharsets.UTF_8));
    }

    @Test
    void acceptsJsonMessageIdsAndSafelyEncodesUnsafeFilenameComponents() throws Exception {
        ArchiveWriter writer = new ArchiveWriter(tempDirectory.resolve("safe").toString());

        ArchiveWriter.ArchivedRecord archived = writer.archive("sentinel.feed.sign", LocalDate.of(2026, 11, 2),
                "../MESSAGE with space/✓", 0, new ByteArrayInputStream(new byte[] {1}));

        assertTrue(archived.path().getFileName().toString().startsWith("~"));
        assertTrue(archived.path().startsWith(tempDirectory.resolve("safe").normalize()));
        assertFalse(tempDirectory.resolve("outside").resolve("MESSAGE_rec0.json").toFile().exists());
        assertThrows(IllegalArgumentException.class, () -> writer.archive("../../outside", LocalDate.of(2026, 11, 2),
                "MESSAGE", 0, new ByteArrayInputStream(new byte[] {1})));
        assertThrows(IllegalArgumentException.class, () -> writer.archive("sentinel.feed.sign", LocalDate.of(2026, 11, 2),
                "MESSAGE", -1, new ByteArrayInputStream(new byte[] {1})));
    }

    @Test
    void rejectsUnsupportedTopicAndEmptyBytes() {
        ArchiveWriter writer = new ArchiveWriter(tempDirectory.resolve("topic").toString());

        assertThrows(IllegalArgumentException.class, () -> writer.archive("other.topic", LocalDate.of(2026, 11, 2),
                "MESSAGE", 0, new ByteArrayInputStream(new byte[] {1})));
        assertThrows(IllegalArgumentException.class, () -> writer.archive("sentinel.feed.sign", LocalDate.of(2026, 11, 2),
                "MESSAGE", 0, new ByteArrayInputStream(new byte[0])));
        assertThrows(IllegalArgumentException.class, () -> writer.archive("sentinel.feed.sign", LocalDate.of(2026, 11, 2),
                "MESSAGE", 0, null));
    }

    @Test
    void orphanReuseAndCleanupRemainExplicitOutsideWriter() throws Exception {
        ArchiveWriter writer = new ArchiveWriter(tempDirectory.resolve("orphan").toString());
        Path target = tempDirectory.resolve("orphan").resolve("sentinel.feed.sign").resolve("2026").resolve("11")
                .resolve("MESSAGE_rec0.json");

        ArchiveWriter.ArchivedRecord orphan = writer.archive("sentinel.feed.sign", LocalDate.of(2026, 11, 2),
                "MESSAGE", 0, new ByteArrayInputStream("orphan-safe".getBytes(StandardCharsets.UTF_8)));

        assertEquals(target, orphan.path());
        assertTrue(Files.exists(target));
        assertThrows(UnsupportedOperationException.class, writer::archiveOrphan);
        assertTrue(Files.exists(target));
    }
}
