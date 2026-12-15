-- V35__subtask_order.sql
-- The subtasks of a task get an order of their own, which people can
-- change: until now they were only listed by creation date.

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
