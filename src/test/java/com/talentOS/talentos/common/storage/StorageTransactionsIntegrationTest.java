package com.talentOS.talentos.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.talentOS.talentos.support.TestcontainersConfiguration;

/**
 * Files follow the fate of the database transaction, with the REAL transaction manager:
 * stored-then-rolled-back files disappear, deleted files survive until (and only if) the commit happens.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class) // real PostgreSQL in Docker, shared by all tests
@ActiveProfiles("test")
class StorageTransactionsIntegrationTest {

    @Autowired
    private FileStorage storage;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @TempDir
    Path uploads;

    @Test
    void storedFileIsRemovedWhenTheTransactionRollsBack() throws IOException {
        Path source = Files.writeString(uploads.resolve("in.tmp"), "resume");
        AtomicReference<String> key = new AtomicReference<>();

        assertThatThrownBy(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            key.set(storage.store("tx-test", source));
            StorageTransactions.deleteOnRollback(storage, key.get());
            throw new IllegalStateException("e.g. the INSERT of the metadata row failed");
        })).isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> storage.load(key.get())).isInstanceOf(StoredFileNotFoundException.class);
    }

    @Test
    void storedFileIsKeptWhenTheTransactionCommits() throws IOException {
        Path source = Files.writeString(uploads.resolve("in.tmp"), "resume");

        String key = new TransactionTemplate(transactionManager).execute(status -> {
            String stored = storage.store("tx-test", source);
            StorageTransactions.deleteOnRollback(storage, stored);
            return stored;
        });

        assertThat(storage.load(key).exists()).isTrue();
        storage.delete(key);
    }

    @Test
    void deletionWaitsForTheCommitAndIsSkippedOnRollback() throws IOException {
        String key = storage.store("tx-test", Files.writeString(uploads.resolve("in.tmp"), "resume"));

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> {
            StorageTransactions.deleteAfterCommit(storage, key);
            assertThat(storage.load(key).exists()).as("still there before the commit").isTrue();
            status.setRollbackOnly();
        });
        assertThat(storage.load(key).exists()).as("rolled back: the row still exists, so must the file").isTrue();

        tx.executeWithoutResult(status -> StorageTransactions.deleteAfterCommit(storage, key));
        assertThatThrownBy(() -> storage.load(key)).isInstanceOf(StoredFileNotFoundException.class);
    }

    @Test
    void refusesToRunOutsideATransaction() {
        assertThatThrownBy(() -> StorageTransactions.deleteAfterCommit(storage, "tx-test/x"))
                .isInstanceOf(IllegalStateException.class);
    }
}
