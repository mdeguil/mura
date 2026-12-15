package io.mura.note;

import io.mura.common.exception.ApiException;
import io.mura.note.dto.NoteRequest;
import io.mura.note.dto.NoteResponse;
import io.mura.project.ProjectAccessGuard;
import io.mura.project.ProjectMember;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * A project's notes and their files. Every member of the project reads,
 * writes, edits and deletes them, as with tasks.
 *
 * <p>Only some kinds of file are taken, known by their extension: pictures,
 * PDFs, office documents, text and zip archives. Never SVG or HTML, which a
 * browser could run. The type a file is served with is decided here from
 * that extension, never taken from the client.
 */
@Service
public class NoteService {

    /** The heaviest file taken, as the multipart limit of the server says too. */
    static final long MAX_FILE_BYTES = 10L * 1024 * 1024;

    /** What each accepted extension is served as. */
    static final Map<String, String> ALLOWED_TYPES = Map.ofEntries(
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("gif", "image/gif"),
            Map.entry("webp", "image/webp"),
            Map.entry("pdf", "application/pdf"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("odt", "application/vnd.oasis.opendocument.text"),
            Map.entry("ods", "application/vnd.oasis.opendocument.spreadsheet"),
            Map.entry("odp", "application/vnd.oasis.opendocument.presentation"),
            Map.entry("txt", "text/plain"),
            Map.entry("csv", "text/csv"),
            Map.entry("zip", "application/zip")
    );

    private final ProjectNoteRepository noteRepository;
    private final NoteAttachmentRepository attachmentRepository;
    private final ProjectAccessGuard access;
    private final AttachmentStorage storage;
    private final long projectQuotaBytes;

    public NoteService(
            ProjectNoteRepository noteRepository,
            NoteAttachmentRepository attachmentRepository,
            ProjectAccessGuard access,
            AttachmentStorage storage,
            @Value("${mura.uploads.project-quota-mb:500}") long projectQuotaMb
    ) {
        this.noteRepository = noteRepository;
        this.attachmentRepository = attachmentRepository;
        this.access = access;
        this.storage = storage;
        this.projectQuotaBytes = projectQuotaMb * 1024 * 1024;
    }

    /**
     * A file ready to be sent back.
     *
     * @param name the name it was sent with
     * @param contentType its type
     * @param sizeBytes its size
     * @param path where it is on disk
     */
    public record AttachmentFile(String name, String contentType, long sizeBytes, Path path) {}

    /**
     * A project's notes.
     *
     * @param userId the caller
     * @param projectId the project
     * @return its notes, the last edited first
     * @throws ApiException 404 if the project does not exist, 403 if the
     *         caller is not on it
     */
    @Transactional(readOnly = true)
    public List<NoteResponse> list(UUID userId, UUID projectId) {
        access.requireMembership(userId, projectId);
        return noteRepository.findAllForProject(projectId).stream()
                .map(NoteResponse::from)
                .toList();
    }

    /**
     * Writes a note, with the caller as its author.
     *
     * @param userId the caller
     * @param projectId the project
     * @param request its title and text
     * @return the note, with no file yet
     */
    @Transactional
    public NoteResponse create(UUID userId, UUID projectId, NoteRequest request) {
        ProjectMember membership = access.requireMembership(userId, projectId);

        ProjectNote note = new ProjectNote();
        note.setProject(membership.getProject());
        note.setAuthor(membership.getUser());
        note.setTitle(request.title().trim());
        note.setContent(blankToNull(request.content()));

        return NoteResponse.from(noteRepository.save(note));
    }

    /**
     * Rewrites a note's title and text; its files stay.
     *
     * @param userId the caller
     * @param projectId the project
     * @param noteId the note
     * @param request the new title and text
     * @return the note
     * @throws ApiException 404 as well if the note is not in that project
     */
    @Transactional
    public NoteResponse update(UUID userId, UUID projectId, UUID noteId, NoteRequest request) {
        access.requireMembership(userId, projectId);
        ProjectNote note = requireNote(projectId, noteId);

        note.setTitle(request.title().trim());
        note.setContent(blankToNull(request.content()));

        return NoteResponse.from(noteRepository.saveAndFlush(note));
    }

    /**
     * Deletes a note and its files.
     *
     * @param userId the caller
     * @param projectId the project
     * @param noteId the note
     */
    @Transactional
    public void delete(UUID userId, UUID projectId, UUID noteId) {
        access.requireMembership(userId, projectId);
        ProjectNote note = requireNote(projectId, noteId);

        note.getAttachments().forEach(a -> storage.deleteAfterCommit(projectId, a.getStorageKey()));
        noteRepository.delete(note);
    }

    /**
     * Attaches a file to a note.
     *
     * @param userId the caller
     * @param projectId the project
     * @param noteId the note
     * @param file the file sent
     * @return the note, with the file last
     * @throws ApiException 400 for an empty file or a kind of file not
     *         taken, 413 past 10 MB or past the project's share of the disk
     */
    @Transactional
    public NoteResponse attach(UUID userId, UUID projectId, UUID noteId, MultipartFile file) {
        ProjectMember membership = access.requireMembership(userId, projectId);
        ProjectNote note = requireNote(projectId, noteId);

        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "error.attachment.empty");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "error.attachment.tooLarge");
        }

        String name = cleanName(file.getOriginalFilename());
        String contentType = ALLOWED_TYPES.get(extensionOf(name));
        if (contentType == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "error.attachment.badType");
        }
        if (attachmentRepository.totalBytesForProject(projectId) + file.getSize() > projectQuotaBytes) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "error.attachment.quota");
        }

        String key;
        try (InputStream content = file.getInputStream()) {
            key = storage.store(projectId, content);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        NoteAttachment attachment = new NoteAttachment();
        attachment.setNote(note);
        attachment.setOriginalName(name);
        attachment.setContentType(contentType);
        attachment.setSizeBytes(file.getSize());
        attachment.setStorageKey(key);
        attachment.setUploadedBy(membership.getUser());
        note.getAttachments().add(attachment);

        return NoteResponse.from(noteRepository.saveAndFlush(note));
    }

    /**
     * A file of a note, to download.
     *
     * @param userId the caller
     * @param projectId the project
     * @param noteId the note
     * @param attachmentId the file
     * @return its name, type and place on disk
     * @throws ApiException 404 if the file is not on that note
     */
    @Transactional(readOnly = true)
    public AttachmentFile download(UUID userId, UUID projectId, UUID noteId, UUID attachmentId) {
        access.requireMembership(userId, projectId);
        NoteAttachment attachment = requireAttachment(requireNote(projectId, noteId), attachmentId);

        return new AttachmentFile(
                attachment.getOriginalName(),
                attachment.getContentType(),
                attachment.getSizeBytes(),
                storage.locate(projectId, attachment.getStorageKey())
        );
    }

    /**
     * Removes a file from a note.
     *
     * @param userId the caller
     * @param projectId the project
     * @param noteId the note
     * @param attachmentId the file
     * @return the note without it
     */
    @Transactional
    public NoteResponse detach(UUID userId, UUID projectId, UUID noteId, UUID attachmentId) {
        access.requireMembership(userId, projectId);
        ProjectNote note = requireNote(projectId, noteId);
        NoteAttachment attachment = requireAttachment(note, attachmentId);

        note.getAttachments().remove(attachment);
        storage.deleteAfterCommit(projectId, attachment.getStorageKey());

        return NoteResponse.from(noteRepository.saveAndFlush(note));
    }

    private ProjectNote requireNote(UUID projectId, UUID noteId) {
        return noteRepository.findByIdAndProjectId(noteId, projectId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "error.note.notFound"));
    }

    private static NoteAttachment requireAttachment(ProjectNote note, UUID attachmentId) {
        return note.getAttachments().stream()
                .filter(a -> a.getId().equals(attachmentId))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "error.attachment.notFound"));
    }

    /**
     * The name to show for a file: its last path segment only, without
     * control characters, at most 255 characters with its extension kept.
     */
    static String cleanName(String sent) {
        String name = sent == null ? "" : sent;
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
        name = name.replaceAll("\\p{Cntrl}", "").strip();
        if (name.isEmpty() || name.equals(".") || name.equals("..")) {
            return "fichier";
        }
        if (name.length() > 255) {
            String extension = extensionOf(name);
            int keep = 255 - extension.length() - 1;
            name = extension.isEmpty() || keep < 1
                    ? name.substring(0, 255)
                    : name.substring(0, keep) + "." + extension;
        }
        return name;
    }

    static String extensionOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text;
    }
}
