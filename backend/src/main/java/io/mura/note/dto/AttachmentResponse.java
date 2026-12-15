package io.mura.note.dto;

import io.mura.note.NoteAttachment;

import java.time.Instant;
import java.util.UUID;

/**
 * A file attached to a note, without its bytes: those come from its own
 * address.
 *
 * @param id the attachment's id
 * @param name the name it was sent with
 * @param contentType its type, as the server decided it
 * @param sizeBytes its size
 * @param image whether it is a picture the page may preview
 * @param createdAt when it was added
 */
public record AttachmentResponse(
        UUID id,
        String name,
        String contentType,
        long sizeBytes,
        boolean image,
        Instant createdAt
) {
    public static AttachmentResponse from(NoteAttachment attachment) {
        return new AttachmentResponse(
                attachment.getId(),
                attachment.getOriginalName(),
                attachment.getContentType(),
                attachment.getSizeBytes(),
                attachment.getContentType().startsWith("image/"),
                attachment.getCreatedAt()
        );
    }
}
