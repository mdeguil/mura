package io.mura.note;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectNoteRepository extends JpaRepository<ProjectNote, UUID> {

    /**
     * A project's notes, the last edited first, with their authors.
     *
     * @param projectId the project
     * @return its notes
     */
    @Query("""
            SELECT n FROM ProjectNote n
            LEFT JOIN FETCH n.author
            WHERE n.project.id = :projectId
            ORDER BY n.updatedAt DESC
            """)
    List<ProjectNote> findAllForProject(@Param("projectId") UUID projectId);

    /**
     * A note, provided it belongs to that project.
     *
     * @param id the note
     * @param projectId the project it must belong to
     * @return the note, or empty
     */
    Optional<ProjectNote> findByIdAndProjectId(UUID id, UUID projectId);

    /**
     * The notes a person wrote, in every project, for their data export.
     *
     * @param authorId the account
     * @return their notes, oldest first
     */
    @Query("""
            SELECT n FROM ProjectNote n
            JOIN FETCH n.project
            WHERE n.author.id = :authorId
            ORDER BY n.createdAt ASC
            """)
    List<ProjectNote> findAllWrittenBy(@Param("authorId") UUID authorId);
}
