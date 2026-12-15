package io.mura.task;

import io.mura.common.exception.ApiException;
import io.mura.project.ProjectAccessGuard;
import io.mura.task.dto.CreateSubtaskRequest;
import io.mura.task.dto.ReorderSubtasksRequest;
import io.mura.task.dto.TaskResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * A task's subtasks. Any member of the project can add, rename, reorder,
 * tick off and delete them, not just its owner.
 *
 * <p>Every change answers with the whole task, because a change to a
 * subtask can move the task itself: a task that was Terminé goes back to
 * En cours as soon as it has an open subtask again, since it is no longer
 * finished.
 */
@Service
@RequiredArgsConstructor
public class SubtaskService {

    private final SubtaskRepository subtaskRepository;
    private final TaskRepository taskRepository;
    private final ProjectAccessGuard access;

    /**
     * Adds a subtask, not ticked off, at the end of the list. A task that
     * was Terminé goes back to En cours.
     *
     * @param userId a member of the project
     * @param projectId the project
     * @param taskId the task
     * @param request the subtask's name
     * @return the task, with its new subtask
     * @throws ApiException 404 if the project does not exist or the task is
     *         not one of its tasks, 403 if the caller is not on the team
     */
    @Transactional
    public TaskResponse create(UUID userId, UUID projectId, UUID taskId, CreateSubtaskRequest request) {
        Task task = requireAccessibleTask(userId, projectId, taskId);

        Subtask subtask = new Subtask();
        subtask.setTask(task);
        subtask.setName(request.name());
        subtask.setPosition(task.getSubtasks().size());
        subtaskRepository.save(subtask);
        task.getSubtasks().add(subtask);
        reopenIfFinished(task);

        return TaskResponse.from(task);
    }

    /**
     * Renames a subtask.
     *
     * @param userId a member of the project
     * @param projectId the project
     * @param taskId the task
     * @param subtaskId the subtask
     * @param request its new name
     * @return the task
     * @throws ApiException 404 if the project, the task or the subtask does
     *         not exist or they do not belong together, 403 if the caller is
     *         not on the team
     */
    @Transactional
    public TaskResponse rename(UUID userId, UUID projectId, UUID taskId, UUID subtaskId, CreateSubtaskRequest request) {
        Task task = requireAccessibleTask(userId, projectId, taskId);
        requireSubtaskInTask(task, subtaskId).setName(request.name());
        return TaskResponse.from(task);
    }

    /**
     * Ticks a subtask off, or reopens it. Reopening one on a task that was
     * Terminé sends the task back to En cours.
     *
     * @param userId a member of the project
     * @param projectId the project
     * @param taskId the task
     * @param subtaskId the subtask
     * @return the task, the subtask flipped
     * @throws ApiException 404 if the project, the task or the subtask does
     *         not exist or they do not belong together, 403 if the caller is
     *         not on the team
     */
    @Transactional
    public TaskResponse toggle(UUID userId, UUID projectId, UUID taskId, UUID subtaskId) {
        Task task = requireAccessibleTask(userId, projectId, taskId);
        Subtask subtask = requireSubtaskInTask(task, subtaskId);
        subtask.setDone(!subtask.isDone());
        if (!subtask.isDone()) {
            reopenIfFinished(task);
        }
        return TaskResponse.from(task);
    }

    /**
     * Puts a task's subtasks in a new order.
     *
     * @param userId a member of the project
     * @param projectId the project
     * @param taskId the task
     * @param request every subtask of the task, in the new order
     * @return the task
     * @throws ApiException 404 if the project or the task does not exist,
     *         403 if the caller is not on the team, 409 unless the list holds
     *         each subtask of the task exactly once
     */
    @Transactional
    public TaskResponse reorder(UUID userId, UUID projectId, UUID taskId, ReorderSubtasksRequest request) {
        Task task = requireAccessibleTask(userId, projectId, taskId);
        List<UUID> order = request.subtaskIds();
        Map<UUID, Subtask> byId = task.getSubtasks().stream()
                .collect(Collectors.toMap(Subtask::getId, Function.identity()));

        if (order.size() != byId.size() || !byId.keySet().equals(new HashSet<>(order))) {
            throw new ApiException(HttpStatus.CONFLICT, "error.subtask.badOrder");
        }

        for (int i = 0; i < order.size(); i++) {
            byId.get(order.get(i)).setPosition(i);
        }
        task.getSubtasks().sort((a, b) -> Integer.compare(a.getPosition(), b.getPosition()));

        return TaskResponse.from(task);
    }

    /**
     * Deletes a subtask; the ones after it move up.
     *
     * @param userId a member of the project
     * @param projectId the project
     * @param taskId the task
     * @param subtaskId the subtask
     * @return the task, without it
     * @throws ApiException 404 if the project, the task or the subtask does
     *         not exist or they do not belong together, 403 if the caller is
     *         not on the team
     */
    @Transactional
    public TaskResponse delete(UUID userId, UUID projectId, UUID taskId, UUID subtaskId) {
        Task task = requireAccessibleTask(userId, projectId, taskId);
        Subtask subtask = requireSubtaskInTask(task, subtaskId);
        task.getSubtasks().remove(subtask);

        List<Subtask> rest = task.getSubtasks();
        for (int i = 0; i < rest.size(); i++) {
            rest.get(i).setPosition(i);
        }

        return TaskResponse.from(task);
    }

    private static void reopenIfFinished(Task task) {
        if (task.getStatus() == TaskStatus.TERMINE) {
            TaskService.moveTo(task, TaskStatus.EN_COURS);
        }
    }

    private Task requireAccessibleTask(UUID userId, UUID projectId, UUID taskId) {
        access.requireMembership(userId, projectId);

        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "error.task.notFound"));

        if (!task.getProject().getId().equals(projectId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "error.task.notFound");
        }

        return task;
    }

    private static Subtask requireSubtaskInTask(Task task, UUID subtaskId) {
        return task.getSubtasks().stream()
                .filter(s -> s.getId().equals(subtaskId))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "error.subtask.notFound"));
    }
}
