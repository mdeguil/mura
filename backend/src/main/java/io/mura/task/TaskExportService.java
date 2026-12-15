package io.mura.task;

import io.mura.common.i18n.Texts;
import io.mura.member.User;
import io.mura.project.Project;
import io.mura.project.ProjectAccessGuard;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * A project's tasks as an Excel workbook (.xlsx), which Google Sheets and
 * LibreOffice open as well: one sheet for the tasks, active and archived,
 * one for their subtasks. Headings and values are in the reader's language.
 *
 * <p>Every value is written as text, a number or a date, never as a
 * formula: a task named {@code =HYPERLINK(...)} stays a name.
 */
@Service
@RequiredArgsConstructor
public class TaskExportService {

    private static final int MAX_COLUMN_WIDTH = 60 * 256;

    private final TaskRepository taskRepository;
    private final ProjectAccessGuard access;

    /**
     * A file ready to send.
     *
     * @param fileName its name, extension included
     * @param content its bytes
     */
    public record ExportFile(String fileName, byte[] content) {}

    /**
     * Builds the workbook of a project's tasks.
     *
     * @param userId the reader, who must be on the team
     * @param projectId the project
     * @return the workbook and the name to give it
     * @throws io.mura.common.exception.ApiException 404 if the project does
     *         not exist, 403 if the reader is not on it
     */
    @Transactional(readOnly = true)
    public ExportFile export(UUID userId, UUID projectId) {
        Project project = access.requireMembership(userId, projectId).getProject();
        Locale locale = Texts.current();

        List<Task> tasks = new ArrayList<>(taskRepository.findAllForProject(projectId, false));
        tasks.addAll(taskRepository.findAllForProject(projectId, true));

        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles styles = new Styles(workbook, locale);
            writeTasks(workbook, styles, locale, tasks);
            writeSubtasks(workbook, styles, locale, tasks);
            workbook.write(out);
            return new ExportFile(fileName(project, locale), out.toByteArray());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void writeTasks(Workbook workbook, Styles styles, Locale locale, List<Task> tasks) {
        Sheet sheet = workbook.createSheet(Texts.get(locale, "export.sheet.tasks"));
        String[] headings = {
                "name", "description", "status", "priority", "start", "end", "assignees",
                "subtasks", "archived", "created", "started", "finished"
        };
        header(sheet, styles, locale, headings);

        int r = 1;
        for (Task task : tasks) {
            Row row = sheet.createRow(r++);
            int c = 0;
            text(row, c++, task.getName());
            text(row, c++, task.getDescription());
            text(row, c++, Texts.get(locale, "export.status." + task.getStatus().name()));
            text(row, c++, Texts.get(locale, "export.priority." + task.getPriority().name()));
            date(row, c++, task.getStartDate(), styles);
            date(row, c++, task.getEndDate(), styles);
            text(row, c++, task.getAssignees().stream()
                    .map(User::getUsername)
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .collect(Collectors.joining(", ")));
            long done = task.getSubtasks().stream().filter(Subtask::isDone).count();
            text(row, c++, task.getSubtasks().isEmpty() ? null : done + "/" + task.getSubtasks().size());
            text(row, c++, Texts.get(locale, task.isArchived() ? "export.yes" : "export.no"));
            date(row, c++, day(task.getCreatedAt()), styles);
            date(row, c++, day(firstReached(task, TaskStatus.EN_COURS)), styles);
            date(row, c++, task.getStatus() == TaskStatus.TERMINE ? day(lastReached(task, TaskStatus.TERMINE)) : null, styles);
        }

        finish(sheet, headings.length, r);
    }

    private void writeSubtasks(Workbook workbook, Styles styles, Locale locale, List<Task> tasks) {
        Sheet sheet = workbook.createSheet(Texts.get(locale, "export.sheet.subtasks"));
        String[] headings = {"task", "subtask", "done"};
        header(sheet, styles, locale, headings);

        int r = 1;
        for (Task task : tasks) {
            for (Subtask subtask : task.getSubtasks()) {
                Row row = sheet.createRow(r++);
                text(row, 0, task.getName());
                text(row, 1, subtask.getName());
                text(row, 2, Texts.get(locale, subtask.isDone() ? "export.yes" : "export.no"));
            }
        }

        finish(sheet, headings.length, r);
    }

    private static void header(Sheet sheet, Styles styles, Locale locale, String[] headings) {
        Row row = sheet.createRow(0);
        for (int c = 0; c < headings.length; c++) {
            Cell cell = row.createCell(c);
            cell.setCellValue(Texts.get(locale, "export.column." + headings[c]));
            cell.setCellStyle(styles.heading);
        }
        sheet.createFreezePane(0, 1);
    }

    /**
     * Adds the filter and sizes the columns to their longest value. The
     * width is counted rather than measured: POI's own measuring needs
     * fonts, which the server's slim image does not have.
     */
    private static void finish(Sheet sheet, int columns, int rows) {
        if (rows > 1) {
            sheet.setAutoFilter(new CellRangeAddress(0, rows - 1, 0, columns - 1));
        }
        int[] longest = new int[columns];
        for (Row row : sheet) {
            for (Cell cell : row) {
                int length = cell.getCellType() == CellType.STRING ? cell.getStringCellValue().length() : 10;
                longest[cell.getColumnIndex()] = Math.max(longest[cell.getColumnIndex()], length);
            }
        }
        for (int c = 0; c < columns; c++) {
            sheet.setColumnWidth(c, Math.min((longest[c] + 3) * 256, MAX_COLUMN_WIDTH));
        }
    }

    private static void text(Row row, int column, String value) {
        if (value != null && !value.isEmpty()) {
            row.createCell(column).setCellValue(value);
        }
    }

    private static void date(Row row, int column, LocalDate value, Styles styles) {
        if (value != null) {
            Cell cell = row.createCell(column);
            cell.setCellValue(value);
            cell.setCellStyle(styles.date);
        }
    }

    private static LocalDate day(Instant instant) {
        return instant == null ? null : instant.atZone(ZoneId.systemDefault()).toLocalDate();
    }

    private static Instant firstReached(Task task, TaskStatus status) {
        return task.getStatusHistory().stream()
                .filter(change -> change.getToStatus() == status)
                .map(TaskStatusChange::getChangedAt)
                .min(Comparator.naturalOrder())
                .orElse(null);
    }

    private static Instant lastReached(Task task, TaskStatus status) {
        return task.getStatusHistory().stream()
                .filter(change -> change.getToStatus() == status)
                .map(TaskStatusChange::getChangedAt)
                .max(Comparator.naturalOrder())
                .orElse(null);
    }

    /**
     * The file's name: the project's, made safe for every system, then the
     * word for tasks and the day, e.g. {@code refonte-site-taches-2026-12-15.xlsx}.
     */
    static String fileName(Project project, Locale locale) {
        String base = project.getName()
                .replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "")
                .trim()
                .replaceAll("\\s+", "-");
        if (base.isEmpty()) {
            base = "mura";
        }
        if (base.length() > 80) {
            base = base.substring(0, 80);
        }
        return base + "-" + Texts.get(locale, "export.fileName") + "-" + LocalDate.now() + ".xlsx";
    }

    /** The two cell styles the sheets use. */
    private static final class Styles {
        final CellStyle heading;
        final CellStyle date;

        Styles(Workbook workbook, Locale locale) {
            Font bold = workbook.createFont();
            bold.setBold(true);
            heading = workbook.createCellStyle();
            heading.setFont(bold);

            date = workbook.createCellStyle();
            date.setDataFormat(workbook.createDataFormat()
                    .getFormat(Texts.ENGLISH.equals(locale) ? "yyyy-mm-dd" : "dd/mm/yyyy"));
        }
    }
}
