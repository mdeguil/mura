# Changelog

**English** | [Français](CHANGELOG.fr.md)

Every version of Mura, newest first. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the numbers follow [Semantic Versioning](https://semver.org/): a new feature raises the middle number, a fix the last one.

## [1.5.0]

### Added

- A **Notes** tab in each project. A note has a title, plain text and files: pictures are shown as thumbnails, other files (PDF, Word, Excel, PowerPoint, OpenDocument, text, CSV, ZIP) are listed to download. Files can be dropped on the note or picked, several at once; on a phone the picker also offers the camera. Every member of the project reads, writes and deletes notes, as with tasks.
- A file weighs at most 10 MB, and a project's files at most 500 MB in all, which `MURA_PROJECT_STORAGE_MB` changes. SVG and HTML files are refused, and every file is downloaded rather than opened in the browser.
- The data export of an account now holds the notes the person wrote.

### Upgrading

- The files are kept in a new Docker volume, `uploads_data`, created by `docker compose up -d`. **Back it up with the database**: [docs/en/backup.md](docs/en/backup.md) gives the commands, and the daily `cron` line there was updated.
- nginx now takes request bodies up to 11 MB on `/api`: rebuild the frontend image (`docker compose up -d --build`, or pull the new images on Azure).

## [1.4.0]

### Changed

Mura is now usable on a phone and a tablet. Every page was checked at 320, 375 and 768 pixels wide, and none is wider than the screen any more.

- The header of a project puts its buttons under its name instead of pushing them off the screen.
- On a phone or a tablet, the task board shows one column at a time, swiped sideways, with the archive last, instead of one column under another down a very long page. Four columns side by side now start at 1024 pixels.
- The Gantt chart scrolls sideways on a narrow screen, the task names staying in view, instead of squeezing the bars into a few pixels.
- The month navigation and the legend of the planning go onto two lines when they need to.
- The task dialog and the project forms take the whole screen of a phone.
- Small buttons on the task cards are bigger to the touch, and form fields no longer make the iPhone zoom in.

## [1.3.0]

### Added

- An "Export (.xlsx)" button in the Tasks tab of a project downloads all its tasks, active and archived, as an Excel file, which Google Sheets and LibreOffice open as well. A first sheet lists each task with its status, priority, dates, people in charge, subtasks done, and when it was created, started and finished; a second sheet lists the subtasks. Headings and values are in the language of the person downloading it, with a filter on every column.

## [1.2.0]

### Added

- A task can be in the charge of several people, up to 20, all members of the project. The picker ticks people on and off and stays open, so several can be chosen at once; the cards show up to three avatars and every name.

### Changed

- When someone leaves a project or their account is deleted, the tasks they were in charge of stay with the other people in charge, if any. The confirmation dialogs say so.

## [1.1.0]

### Added

- A priority on every task: Low, Normal, High or Urgent, Normal by default. It is chosen when the task is created and changed from its dialog; each board column shows the most pressing tasks first, and the cards show any priority other than Normal.
- A task's name and description can be changed after it is created, from its dialog, along with its status, priority, dates and person in charge, all saved together.
- Subtasks can be renamed (click on one) and put in another order (drag it by its handle, or Space then the arrow keys).

### Changed

- A task can go from any status to any other, back included: a task marked done by mistake can be reopened. Every change, forwards or back, is listed in the task's history with its date and time. A task still cannot be marked done while one of its subtasks is open.
- Adding a subtask to a done task, or unticking one of its subtasks, sends it back to In progress, since it is no longer finished.
- The delete button of a subtask is always visible, so it can be reached on a touch screen.

## [1.0.1]

The version in use before this changelog was started. Mura then offered:

- projects with their information, team, invitations and status, archived or deleted by their owner;
- tasks with a start and an end date, one person in charge, subtasks and the history of their status, on a board and in a planning (Gantt chart and month calendar);
- groups of people, the contacts book, notifications;
- administration of accounts, groups, project types and sign-up invitations;
- the interface in French and in English, a light and a dark theme.
