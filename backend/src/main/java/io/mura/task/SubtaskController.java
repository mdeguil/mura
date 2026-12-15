package io.mura.task;

import io.mura.task.dto.CreateSubtaskRequest;
import io.mura.task.dto.ReorderSubtasksRequest;
import io.mura.task.dto.TaskResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * A task's subtasks, under
 * {@code /api/projects/{projectId}/tasks/{taskId}/subtasks}. Any member of
 * the project may use them. Each call answers with the whole task, which a
 * change to a subtask can move (see {@link SubtaskService}).
 */
@RestController
@RequestMapping("/api/projects/{projectId}/tasks/{taskId}/subtasks")
@RequiredArgsConstructor
public class SubtaskController {

    private final SubtaskService subtaskService;

    /**
     * {@code POST .../subtasks}: adds a subtask, not ticked off, at the end.
     *
     * @param userId the signed-in account
     * @param projectId the project
     * @param taskId the task
     * @param request the subtask's name
     * @return 201 with the task
     */
    @PostMapping
    public ResponseEntity<TaskResponse> create(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID projectId,
            @PathVariable UUID taskId,
            @Valid @RequestBody CreateSubtaskRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(subtaskService.create(userId, projectId, taskId, request));
    }

    /**
     * {@code PUT .../subtasks/order}: puts the subtasks in a new order.
     *
     * @param userId the signed-in account
     * @param projectId the project
     * @param taskId the task
     * @param request every subtask, in the new order
     * @return 200 with the task
     */
    @PutMapping("/order")
    public ResponseEntity<TaskResponse> reorder(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID projectId,
            @PathVariable UUID taskId,
            @Valid @RequestBody ReorderSubtasksRequest request
    ) {
        return ResponseEntity.ok(subtaskService.reorder(userId, projectId, taskId, request));
    }

    /**
     * {@code PUT .../subtasks/{subtaskId}}: renames a subtask.
     *
     * @param userId the signed-in account
     * @param projectId the project
     * @param taskId the task
     * @param subtaskId the subtask
     * @param request its new name
     * @return 200 with the task
     */
    @PutMapping("/{subtaskId}")
    public ResponseEntity<TaskResponse> rename(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID projectId,
            @PathVariable UUID taskId,
            @PathVariable UUID subtaskId,
            @Valid @RequestBody CreateSubtaskRequest request
    ) {
        return ResponseEntity.ok(subtaskService.rename(userId, projectId, taskId, subtaskId, request));
    }

    /**
     * {@code PATCH .../subtasks/{subtaskId}/toggle}: ticks a subtask off, or
     * reopens it.
     *
     * @param userId the signed-in account
     * @param projectId the project
     * @param taskId the task
     * @param subtaskId the subtask
     * @return 200 with the task
     */
    @PatchMapping("/{subtaskId}/toggle")
    public ResponseEntity<TaskResponse> toggle(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID projectId,
            @PathVariable UUID taskId,
            @PathVariable UUID subtaskId
    ) {
        return ResponseEntity.ok(subtaskService.toggle(userId, projectId, taskId, subtaskId));
    }

    /**
     * {@code DELETE .../subtasks/{subtaskId}}: deletes a subtask.
     *
     * @param userId the signed-in account
     * @param projectId the project
     * @param taskId the task
     * @param subtaskId the subtask
     * @return 200 with the task
     */
    @DeleteMapping("/{subtaskId}")
    public ResponseEntity<TaskResponse> delete(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID projectId,
            @PathVariable UUID taskId,
            @PathVariable UUID subtaskId
    ) {
        return ResponseEntity.ok(subtaskService.delete(userId, projectId, taskId, subtaskId));
    }
}
