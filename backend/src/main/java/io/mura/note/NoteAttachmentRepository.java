package io.mura.note;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface NoteAttachmentRepository extends JpaRepository<NoteAttachment, UUID> {

    /**
     * How much the files of a project's notes weigh, to hold it to its
     * share of the disk.
     *
     * @param projectId the project
     * @return the total, in bytes; 0 for none
     */
    @Query("""
            SELECT COALESCE(SUM(a.sizeBytes), 0) FROM NoteAttachment a
            WHERE a.note.project.id = :projectId
            """)
    long totalBytesForProject(@Param("projectId") UUID projectId);
}
