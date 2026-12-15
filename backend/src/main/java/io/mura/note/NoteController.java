package io.mura.note;

import io.mura.common.exception.ApiException;
import io.mura.note.dto.NoteRequest;
import io.mura.note.dto.NoteResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

/**
 * A project's notes, under {@code /api/projects/{projectId}/notes}. Every
 * member of the project may use them; the rules are in {@link NoteService}.
 */
@RestController
@RequestMapping("/api/projects/{projectId}/notes")
@RequiredArgsConstructor
public class NoteController {

    private final NoteService noteService;

    /**
     * {@code GET .../notes}: the project's notes.
     *
     * @param userId the signed-in account
     * @param projectId the project
     * @return 200 with the notes, the last edited first
     */
    @GetMapping
    public ResponseEntity<List<NoteResponse>> list(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID projectId
    ) {
        return ResponseEntity.ok(noteService.list(userId, projectId));
    }

    /**
     * {@code POST .../notes}: writes a note.
     *
     * @param userId the signed-in account
     * @param projectId the project
     * @param request its title and text
     * @return 201 with the note
     */
    @PostMapping
    public ResponseEntity<NoteResponse> create(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID projectId,
            @Valid @RequestBody NoteRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(noteService.create(userId, projectId, request));
    }

    /**
     * {@code PUT .../notes/{noteId}}: rewrites a note's title and text.
     *
     * @param userId the signed-in account
     * @param projectId the project
     * @param noteId the note
     * @param request the new title and text
     * @return 200 with the note
     */
    @PutMapping("/{noteId}")
    public ResponseEntity<NoteResponse> update(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID projectId,
            @PathVariable UUID noteId,
            @Valid @RequestBody NoteRequest request
    ) {
        return ResponseEntity.ok(noteService.update(userId, projectId, noteId, request));
    }

    /**
     * {@code DELETE .../notes/{noteId}}: deletes a note and its files.
     *
     * @param userId the signed-in account
     * @param projectId the project
     * @param noteId the note
     * @return 204
     */
    @DeleteMapping("/{noteId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID projectId,
            @PathVariable UUID noteId
    ) {
        noteService.delete(userId, projectId, noteId);
        return ResponseEntity.noContent().build();
    }

    /**
     * {@code POST .../notes/{noteId}/attachments}: attaches one file, sent
     * as the {@code file} part of a multipart form.
     *
     * @param userId the signed-in account
     * @param projectId the project
     * @param noteId the note
     * @param file the file
     * @return 201 with the note
     */
    @PostMapping(path = "/{noteId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<NoteResponse> attach(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID projectId,
            @PathVariable UUID noteId,
            @RequestParam("file") MultipartFile file
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(noteService.attach(userId, projectId, noteId, file));
    }

    /**
     * {@code GET .../notes/{noteId}/attachments/{attachmentId}}: downloads a
     * file. Always as an attachment, and anything but a picture as bare
     * bytes, so that a browser never opens it as a page of this site.
     *
     * @param userId the signed-in account
     * @param projectId the project
     * @param noteId the note
     * @param attachmentId the file
     * @return 200 with the file
     */
    @GetMapping("/{noteId}/attachments/{attachmentId}")
    public ResponseEntity<Resource> download(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID projectId,
            @PathVariable UUID noteId,
            @PathVariable UUID attachmentId
    ) {
        NoteService.AttachmentFile file = noteService.download(userId, projectId, noteId, attachmentId);
        if (!Files.isReadable(file.path())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "error.attachment.notFound");
        }

        MediaType type = file.contentType().startsWith("image/")
                ? MediaType.parseMediaType(file.contentType())
                : MediaType.APPLICATION_OCTET_STREAM;

        return ResponseEntity.ok()
                .contentType(type)
                .contentLength(file.sizeBytes())
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.name(), StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .body(new FileSystemResource(file.path()));
    }

    /**
     * {@code DELETE .../notes/{noteId}/attachments/{attachmentId}}: removes
     * a file from its note.
     *
     * @param userId the signed-in account
     * @param projectId the project
     * @param noteId the note
     * @param attachmentId the file
     * @return 200 with the note
     */
    @DeleteMapping("/{noteId}/attachments/{attachmentId}")
    public ResponseEntity<NoteResponse> detach(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID projectId,
            @PathVariable UUID noteId,
            @PathVariable UUID attachmentId
    ) {
        return ResponseEntity.ok(noteService.detach(userId, projectId, noteId, attachmentId));
    }
}
