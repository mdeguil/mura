package io.mura.task;

/**
 * How pressing a task is. The board sorts each column by it, most pressing
 * first.
 */
public enum TaskPriority {
    /** Can wait. */
    BASSE,
    /** The usual case, and where a task starts unless told otherwise. */
    NORMALE,
    /** To deal with before the others. */
    HAUTE,
    /** To deal with now. */
    URGENTE
}
