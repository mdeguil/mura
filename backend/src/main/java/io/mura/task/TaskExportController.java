package io.mura.task;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * {@code GET /api/projects/{projectId}/tasks/export}: a project's tasks as
 * an Excel file, for any member of the project.
 */
@RestController
@RequestMapping("/api/projects/{projectId}/tasks/export")
@RequiredArgsConstructor
public class TaskExportController {

    /** The media type of an .xlsx file. */
    static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final TaskExportService exportService;

    /**
     * Downloads the workbook.
     *
     * @param userId the signed-in account
     * @param projectId the project
     * @return 200 with the file, as an attachment
     * @see TaskExportService#export(UUID, UUID)
     */
    @GetMapping
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal UUID userId, @PathVariable UUID projectId) {
        TaskExportService.ExportFile file = exportService.export(userId, projectId);
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.fileName(), StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .body(file.content());
    }
}
