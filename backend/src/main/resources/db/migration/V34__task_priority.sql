-- V34__task_priority.sql
-- A task gets a priority, Normale unless said otherwise.

ALTER TABLE tasks ADD COLUMN priority VARCHAR(16) NOT NULL DEFAULT 'NORMALE';
