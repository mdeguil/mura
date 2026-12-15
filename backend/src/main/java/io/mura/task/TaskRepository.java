package io.mura.task;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/** The tasks. */
public interface TaskRepository extends JpaRepository<Task, UUID> {

    /**
     * A project's tasks, active or archived. The people in charge are
     * fetched with the rows: the board shows them on every card, which would
     * otherwise be one query per task.
     *
     * @param projectId the project
     * @param archived true for the archived tasks, false for the others
     * @return the tasks, by start date
     */
    @Query("""
            SELECT DISTINCT t FROM Task t
            LEFT JOIN FETCH t.assignees
            WHERE t.project.id = :projectId AND t.archived = :archived
            ORDER BY t.startDate ASC
            """)
    List<Task> findAllForProject(@Param("projectId") UUID projectId, @Param("archived") boolean archived);

    /**
     * How many tasks a person is in charge of, across projects.
     *
     * @param userId the person
     * @return the number of tasks they are one of the people in charge of
     */
    @Query("SELECT COUNT(t) FROM Task t JOIN t.assignees a WHERE a.id = :userId")
    long countAssignedTo(@Param("userId") UUID userId);

    /**
     * Takes a person off the tasks of a project, once they leave its team:
     * the tasks stay, with whoever else is in charge of them.
     *
     * @param projectId the project
     * @param userId the person leaving
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            DELETE FROM task_assignees
            WHERE user_id = :userId
              AND task_id IN (SELECT id FROM tasks WHERE project_id = :projectId)
            """, nativeQuery = true)
    void removeAssignee(@Param("projectId") UUID projectId, @Param("userId") UUID userId);

    /**
     * Every task a person is in charge of, across projects, for the export
     * of their own data.
     *
     * @param userId the person
     * @return their tasks with their projects, by start date
     */
    @Query("""
            SELECT t FROM Task t
            JOIN FETCH t.project
            JOIN t.assignees a
            WHERE a.id = :userId
            ORDER BY t.startDate
            """)
    List<Task> findAllAssignedTo(@Param("userId") UUID userId);
}
