# Architecture

**English** | [Français](../fr/architecture.md)

## Overview

Mura follows a classic client/server architecture with a decoupled frontend and backend.

```
┌─────────────────┐        ┌──────────────────────┐        ┌────────────┐
│  React (Vite)   │──HTTP──│  Spring Boot REST API │──JPA───│ PostgreSQL │
│  + Tailwind CSS │        │  + Spring Security    │        │            │
│  + Zustand      │        │  + Flyway             │        │            │
└─────────────────┘        └──────────────────────┘        └────────────┘
```

## Backend (Spring Boot)

Packages are organized **by feature**, not by layer:

- `auth/` — sign-in, sign-up, the account's own settings, the data export (RGPD)
- `signup/` — invitations to create an account
- `admin/` — accounts and groups seen by an administrator
- `member/` — user profiles, the directory and the carnet (contacts)
- `group/` — groups of people, added to projects in one go
- `project/` — projects, their members, roles and invitations, project types
- `task/` — tasks, subtasks, assignees, priorities, the `.xlsx` export
- `note/` — a project's notes and the files attached to them
- `notification/` — the bell
- `mail/` — e-mails, sent after the transaction commits
- `common/` — JWT config, security, exception handling, messages (fr/en)

Each feature contains: `Entity`, `Repository`, `Service`, `Controller`, `DTO`.

## Frontend (React)

- **Routing**: React Router v6
- **State**: Zustand (lightweight, no boilerplate)
- **API calls**: Axios with JWT interceptor
- **Drag & drop**: @hello-pangea/dnd (maintained fork of react-beautiful-dnd)
- **Styling**: Tailwind CSS

## Authentication

JWT-based auth:
1. User logs in → backend returns a signed JWT
2. Frontend stores JWT in localStorage via Zustand persist
3. Axios interceptor automatically adds `Authorization: Bearer <token>` to all requests
4. 401 responses trigger automatic logout and redirect to `/login`

## Files attached to notes

The bytes are not in the database. `note/AttachmentStorage` writes them under `mura.uploads.dir` (`/data/uploads` in Docker, the `uploads_data` volume), one folder per project, each file named by a random key: the name a file was sent with is only stored as text, never used as a path. The disk is kept in step with the transaction by hand: a file written for a transaction that rolls back is removed, and a file or a project's folder is removed only after the deletion commits.

Only some extensions are taken (pictures, PDF, Office and OpenDocument, text, CSV, ZIP; never SVG or HTML), 10 MB a file, `MURA_PROJECT_STORAGE_MB` per project. Downloads always come as attachments with `X-Content-Type-Options: nosniff`, as `application/octet-stream` unless they are pictures; the page shows pictures from `blob:` addresses, which the CSP allows.

## Database migrations

All schema changes go through **Flyway** migrations in `backend/src/main/resources/db/migration/`.  
Naming convention: `V{version}__{description}.sql` (e.g. `V2__add_card_attachments.sql`)
