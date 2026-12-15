package io.mura.task.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

/**
 * The new order of a task's subtasks.
 *
 * @param subtaskIds every subtask of the task, each once, in the order
 *        they are to be shown
 */
public record ReorderSubtasksRequest(
        @NotNull(message = "{validation.subtask.orderRequired}")
        List<@NotNull UUID> subtaskIds
) {}
