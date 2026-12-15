-- V37__project_notes.sql
-- A project's notes: free text written by its members, each with files
-- attached. The files themselves live on disk (mura.uploads.dir), under
-- <project id>/<storage key>; a row here only says where to find one.

CREATE TABLE project_notes (
    id         UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id UUID         NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    -- A note outlives the account that wrote it, which then shows as gone.
    author_id  UUID         REFERENCES users(id) ON DELETE SET NULL,
    title      VARCHAR(255) NOT NULL,
    content    TEXT         CHECK (char_length(content) <= 20000),
    created_at TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE INDEX idx_project_notes_project_id ON project_notes(project_id);

CREATE TABLE note_attachments (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    note_id       UUID         NOT NULL REFERENCES project_notes(id) ON DELETE CASCADE,
    -- The name the file was sent with, shown and used for downloads only:
    -- never a path on disk.
    original_name VARCHAR(255) NOT NULL,
    content_type  VARCHAR(127) NOT NULL,
    size_bytes    BIGINT       NOT NULL CHECK (size_bytes >= 0),
    storage_key   VARCHAR(64)  NOT NULL UNIQUE,
    uploaded_by   UUID         REFERENCES users(id) ON DELETE SET NULL,
    created_at    TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE INDEX idx_note_attachments_note_id ON note_attachments(note_id);
