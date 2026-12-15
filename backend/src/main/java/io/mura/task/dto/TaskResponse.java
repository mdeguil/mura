package io.mura.task.dto;

import io.mura.member.User;
import io.mura.member.dto.UserResponse;
import io.mura.task.Task;
import io.mura.task.TaskPriority;
import io.mura.task.TaskStatus;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * A task, with everything the board, the planning and the detail panel
 * show.
 *
 * @param id the task's id
 * @param name its name
 * @param description its description, or null
 * @param status where it stands
 * @param priority how pressing it is
 * @param startDate its first day
 * @param endDate its last day
 * @param archived whether it is archived
 * @param assignees who is in charge, by name; empty for nobody
 * @param subtasks its subtasks, in their order
 * @param statusHistory its status changes, oldest first, the creation
 *        included
 */
public record TaskResponse(
        UUID id,
        String name,
        String description,
        TaskStatus status,
        TaskPriority priority,
        LocalDate startDate,
        LocalDate endDate,
        boolean archived,
        List<UserResponse> assignees,
        List<SubtaskResponse> subtasks,
        List<TaskStatusChangeResponse> statusHistory
) {
    /**
     * Reads a task with its subtasks and history.
     *
     * @param task the task
     * @return it as the client sees it
     */
    public static TaskResponse from(Task task) {
        return new TaskResponse(
                task.getId(),
                task.getName(),
                task.getDescription(),
                task.getStatus(),
                task.getPriority(),
                task.getStartDate(),
                task.getEndDate(),
                task.isArchived(),
                task.getAssignees().stream()
                        .sorted(Comparator.comparing(User::getUsername, String.CASE_INSENSITIVE_ORDER))
                        .map(UserResponse::from)
                        .toList(),
                task.getSubtasks().stream().map(SubtaskResponse::from).toList(),
                task.getStatusHistory().stream().map(TaskStatusChangeResponse::from).toList()
        );
    }
}
