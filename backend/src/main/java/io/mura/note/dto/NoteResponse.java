package io.mura.note.dto;

import io.mura.member.dto.UserResponse;
import io.mura.note.ProjectNote;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A note with its files.
 *
 * @param id the note's id
 * @param title its title
 * @param content its text, or null
 * @param author who wrote it, or null once their account is gone
 * @param attachments its files, oldest first
 * @param createdAt when it was written
 * @param updatedAt when its text last changed
 */
public record NoteResponse(
        UUID id,
        String title,
        String content,
        UserResponse author,
        List<AttachmentResponse> attachments,
        Instant createdAt,
        Instant updatedAt
) {
    public static NoteResponse from(ProjectNote note) {
        return new NoteResponse(
                note.getId(),
                note.getTitle(),
                note.getContent(),
                note.getAuthor() == null ? null : UserResponse.from(note.getAuthor()),
                note.getAttachments().stream().map(AttachmentResponse::from).toList(),
                note.getCreatedAt(),
                note.getUpdatedAt()
        );
    }
}
