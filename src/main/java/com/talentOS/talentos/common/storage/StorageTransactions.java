package com.talentOS.talentos.common.storage;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Keeps files and database rows consistent although the filesystem is not part of the transaction.
 *
 * <ul>
 *   <li>Upload: the file is written first, then the row. If the transaction rolls back, the row never existed,
 *       so the file is deleted ({@link #deleteOnRollback}): a compensating action.</li>
 *   <li>Delete: the row is deleted, but the file only goes AFTER the commit ({@link #deleteAfterCommit}).
 *       Deleting it immediately would leave a row pointing at nothing if the transaction then rolled back.</li>
 * </ul>
 * Worst case (the process dies between commit and delete) is an orphan file: invisible and harmless, and a
 * periodic sweeper can remove it. The opposite error, a row whose file is gone, can never happen.
 */
public final class StorageTransactions {

    private StorageTransactions() {
    }

    public static void deleteOnRollback(FileStorage storage, String key) {
        register(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    storage.delete(key);
                }
            }
        });
    }

    public static void deleteAfterCommit(FileStorage storage, String key) {
        register(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storage.delete(key);
            }
        });
    }

    private static void register(TransactionSynchronization synchronization) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("File changes must happen inside a transaction");
        }
        TransactionSynchronizationManager.registerSynchronization(synchronization);
    }
}
