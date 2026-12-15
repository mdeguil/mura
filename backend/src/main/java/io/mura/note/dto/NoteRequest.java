package io.mura.note.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Writing or editing a note. Editing replaces both fields.
 *
 * @param title up to 255 characters
 * @param content plain text, up to 20,000 characters, or null
 */
public record NoteRequest(
        @NotBlank(message = "{validation.note.titleRequired}")
        @Size(max = 255, message = "{validation.note.titleTooLong}")
        String title,

        @Size(max = 20000, message = "{validation.note.contentTooLong}")
        String content
) {}
