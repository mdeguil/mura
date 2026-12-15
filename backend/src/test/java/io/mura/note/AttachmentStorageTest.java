package io.mura.note;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The disk kept in step with the database by hand: nothing left behind by
 * a rollback, nothing removed before a commit.
 */
class AttachmentStorageTest {

    @TempDir
    Path root;

    private AttachmentStorage storage;
    private final UUID project = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        storage = new AttachmentStorage(root.toString());
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    private static void complete(int status) {
        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            if (status == TransactionSynchronization.STATUS_COMMITTED) {
                sync.afterCommit();
            }
            sync.afterCompletion(status);
        }
    }

    @Test
    void aFileWrittenForARolledBackTransactionGoesAgain() {
        String key = storage.store(project, new ByteArrayInputStream(new byte[]{1, 2, 3}));
        assertThat(storage.locate(project, key)).exists();

        complete(TransactionSynchronization.STATUS_ROLLED_BACK);

        assertThat(storage.locate(project, key)).doesNotExist();
    }

    @Test
    void aFileStaysOnceItsTransactionCommits() {
        String key = storage.store(project, new ByteArrayInputStream(new byte[]{1}));

        complete(TransactionSynchronization.STATUS_COMMITTED);

        assertThat(storage.locate(project, key)).exists();
        try (var files = Files.list(root.resolve(project.toString()))) {
            assertThat(files).hasSize(1);
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void filesAndFoldersAreRemovedOnlyAfterTheCommit() {
        String key = storage.store(project, new ByteArrayInputStream(new byte[]{1}));
        complete(TransactionSynchronization.STATUS_COMMITTED);
        TransactionSynchronizationManager.clearSynchronization();
        TransactionSynchronizationManager.initSynchronization();

        storage.deleteAfterCommit(project, key);
        storage.deleteProjectAfterCommit(project);
        assertThat(storage.locate(project, key)).exists();

        complete(TransactionSynchronization.STATUS_COMMITTED);

        assertThat(root.resolve(project.toString())).doesNotExist();
    }

    @Test
    void onlyItsOwnKeysAreFound() {
        assertThatThrownBy(() -> storage.locate(project, "../../etc/passwd"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.locate(project, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
