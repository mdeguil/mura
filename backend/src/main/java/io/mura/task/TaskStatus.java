package io.mura.task;

/**
 * Where a task stands. A task can go from any of these to any other, back
 * included, since work that was thought finished sometimes is not; every
 * change is kept in the task's history.
 */
public enum TaskStatus {
    /** Not started. Where a task begins unless told otherwise. */
    A_FAIRE,
    /** Under way. */
    EN_COURS,
    /** Done. Reached only once every subtask is ticked off. */
    TERMINE
}
