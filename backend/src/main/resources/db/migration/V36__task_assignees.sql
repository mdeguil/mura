-- V36__task_assignees.sql
-- A task can now be in the charge of several people. The single
-- tasks.assignee_id becomes a table of its own, filled from it.

CREATE TABLE task_assignees (
    task_id UUID NOT NULL REFERENCES tasks(id) ON DELETE CASCADE,
    -- An account that goes simply leaves the tasks it was in charge of.
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    PRIMARY KEY (task_id, user_id)
);

CREATE INDEX idx_task_assignees_user_id ON task_assignees(user_id);

INSERT INTO task_assignees (task_id, user_id)
SELECT id, assignee_id FROM tasks WHERE assignee_id IS NOT NULL;

ALTER TABLE tasks DROP COLUMN assignee_id;
