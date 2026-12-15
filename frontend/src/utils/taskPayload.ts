import type { Task, TaskPriority, TaskStatus } from '../types'

/** The fields of a task that can be changed; those left out keep their value. */
export type TaskChanges = {
    name?: string
    description?: string
    priority?: TaskPriority
    status?: TaskStatus
    assigneeId?: string | null
    startDate?: string
    endDate?: string
}

/**
 * The body of a task update. The task endpoint takes a full representation,
 * so every field has to be resent on any change. Building the body here
 * keeps a status update from silently dropping the assignee (and the other
 * way round).
 *
 * @param task the task as it stands
 * @param changes the fields to change; `assigneeId: null` unassigns, while
 *        leaving it out keeps the current assignee
 * @returns the full body for `PUT /projects/{id}/tasks/{taskId}`
 */
export function taskPayload(task: Task, changes: TaskChanges = {}) {
    return {
        name: changes.name ?? task.name,
        description: changes.description ?? task.description,
        status: changes.status ?? task.status,
        priority: changes.priority ?? task.priority,
        startDate: changes.startDate ?? task.startDate,
        endDate: changes.endDate ?? task.endDate,
        assigneeId: changes.assigneeId !== undefined ? changes.assigneeId : (task.assignee?.id ?? null),
    }
}
