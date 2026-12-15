-- V34__task_priority_and_subtask_order.sql
-- A task gets a priority, Normale unless said otherwise, and the subtasks
-- of a task an order of their own, which people can change: until now
-- they were only listed by creation date.

ALTER TABLE tasks ADD COLUMN priority VARCHAR(16) NOT NULL DEFAULT 'NORMALE';

ALTER TABLE subtasks ADD COLUMN position INT;

-- The existing subtasks keep the order they were shown in.
UPDATE subtasks s
SET position = o.n
FROM (
    SELECT id, ROW_NUMBER() OVER (PARTITION BY task_id ORDER BY created_at, id) - 1 AS n
    FROM subtasks
) o
WHERE s.id = o.id;

ALTER TABLE subtasks ALTER COLUMN position SET NOT NULL;
