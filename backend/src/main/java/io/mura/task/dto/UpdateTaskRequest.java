package io.mura.task.dto;

import io.mura.task.TaskPriority;
import io.mura.task.TaskStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Editing a task. It replaces every field, so the client resends what it
 * does not change.
 *
 * @param name up to 255 characters
 * @param description up to 2000 characters, or null
 * @param status where it stands now, any status, back included
 * @param priority how pressing it is
 * @param startDate its first day
 * @param endDate its last day
 * @param assigneeIds who is in charge, up to 20 people, or null or empty
 *        for nobody; the service checks they are on the project's team
 */
public record UpdateTaskRequest(
        @NotBlank(message = "{validation.task.nameRequired}")
        @Size(max = 255, message = "{validation.task.nameTooLong}")
        String name,

        @Size(max = 2000, message = "{validation.description.tooLong}")
        String description,

        @NotNull(message = "{validation.status.required}")
        TaskStatus status,

        @NotNull(message = "{validation.priority.required}")
        TaskPriority priority,

        @NotNull(message = "{validation.task.startRequired}")
        LocalDate startDate,

        @NotNull(message = "{validation.task.endRequired}")
        LocalDate endDate,

        @Size(max = 20, message = "{validation.task.tooManyAssignees}")
        List<@NotNull UUID> assigneeIds
) {}
