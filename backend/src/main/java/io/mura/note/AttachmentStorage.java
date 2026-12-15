package io.mura.note;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Where the files attached to notes are kept: a folder per project under
 * {@code mura.uploads.dir}, each file named by a random key. The name the
 * file was sent with never reaches the disk, so nothing sent can point
 * outside that folder.
 *
 * <p>The disk is not part of the database's transaction, so the two are
 * kept in step by hand: a file written for a transaction that rolls back
 * is removed again, and a file is removed only once the deletion of its
 * row has committed.
 */
@Component
public class AttachmentStorage {

    private static final Logger log = LoggerFactory.getLogger(AttachmentStorage.class);
    private static final Pattern KEY = Pattern.compile("[0-9a-f]{32}");

    private final Path root;

    public AttachmentStorage(@Value("${mura.uploads.dir}") String root) {
        this.root = Path.of(root).toAbsolutePath().normalize();
    }

    /**
     * Writes a file under a new key. Should the current transaction roll
     * back, the file goes again.
     *
     * @param projectId the project the note belongs to
     * @param content the bytes, read to the end
     * @return the key to find the file again
     * @throws UncheckedIOException if the disk refuses
     */
    public String store(UUID projectId, InputStream content) {
        String key = UUID.randomUUID().toString().replace("-", "");
        Path target = locate(projectId, key);

        try {
            Files.createDirectories(target.getParent());
            Path partial = Files.createTempFile(target.getParent(), key, ".part");
            try {
                Files.copy(content, partial, StandardCopyOption.REPLACE_EXISTING);
                Files.move(partial, target, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(partial);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not store an attachment", e);
        }

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        deleteQuietly(target);
                    }
                }
            });
        }
        return key;
    }

    /**
     * Where a stored file is.
     *
     * @param projectId its project
     * @param key its key
     * @return its path, inside the project's folder
     * @throws IllegalArgumentException for a key this class did not make
     */
    public Path locate(UUID projectId, String key) {
        if (key == null || !KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Not a storage key");
        }
        return projectFolder(projectId).resolve(key);
    }

    /**
     * Removes a file once the current transaction commits, or at once
     * outside of one.
     *
     * @param projectId its project
     * @param key its key
     */
    public void deleteAfterCommit(UUID projectId, String key) {
        Path file = locate(projectId, key);
        afterCommit(() -> deleteQuietly(file));
    }

    /**
     * Removes a project's whole folder once the current transaction
     * commits: the project is gone, and its notes with it.
     *
     * @param projectId the project
     */
    public void deleteProjectAfterCommit(UUID projectId) {
        Path folder = projectFolder(projectId);
        afterCommit(() -> deleteFolder(folder));
    }

    private Path projectFolder(UUID projectId) {
        return root.resolve(projectId.toString());
    }

    private static void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    private static void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.warn("Could not delete attachment {}", file, e);
        }
    }

    private static void deleteFolder(Path folder) {
        if (!Files.isDirectory(folder)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(folder)) {
            paths.sorted(Comparator.reverseOrder()).forEach(AttachmentStorage::deleteQuietly);
        } catch (IOException e) {
            log.warn("Could not delete attachments folder {}", folder, e);
        }
    }
}
