package io.mura.note;

import io.mura.common.exception.ApiException;
import io.mura.note.dto.AttachmentResponse;
import io.mura.note.dto.NoteResponse;
import io.mura.support.ControllerTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class NoteControllerTest extends ControllerTestSupport {

    private static final UUID PROJECT = UUID.randomUUID();
    private static final UUID NOTE = UUID.randomUUID();
    private static final UUID FILE = UUID.randomUUID();

    @Mock
    private NoteService noteService;

    @TempDir
    Path disk;

    @BeforeEach
    void setUp() {
        mount(new NoteController(noteService));
    }

    private static NoteResponse aNote(AttachmentResponse... files) {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        return new NoteResponse(NOTE, "Compte rendu", "Texte", null, List.of(files), now, now);
    }

    @Test
    void theListAnswersForTheCaller() throws Exception {
        when(noteService.list(ME, PROJECT)).thenReturn(List.of(aNote()));

        mvc.perform(get("/api/projects/{p}/notes", PROJECT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Compte rendu"));
    }

    @Test
    void aNoteNeedsATitle() throws Exception {
        mvc.perform(withJson(post("/api/projects/{p}/notes", PROJECT), Map.of("content", "x")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("title"));
        mvc.perform(withJson(put("/api/projects/{p}/notes/{n}", PROJECT, NOTE),
                        Map.of("title", "ok", "content", "x".repeat(20001))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("content"));
        verifyNoInteractions(noteService);
    }

    @Test
    void writingAnswers201AndDeleting204() throws Exception {
        when(noteService.create(eq(ME), eq(PROJECT), any())).thenReturn(aNote());

        mvc.perform(withJson(post("/api/projects/{p}/notes", PROJECT), Map.of("title", "Compte rendu")))
                .andExpect(status().isCreated());
        mvc.perform(delete("/api/projects/{p}/notes/{n}", PROJECT, NOTE))
                .andExpect(status().isNoContent());
        verify(noteService).delete(ME, PROJECT, NOTE);
    }

    @Test
    void aFileIsSentAsTheFilePartOfAForm() throws Exception {
        AttachmentResponse plan = new AttachmentResponse(FILE, "plan.pdf", "application/pdf", 3, false, Instant.now());
        when(noteService.attach(eq(ME), eq(PROJECT), eq(NOTE), any())).thenReturn(aNote(plan));

        mvc.perform(multipart("/api/projects/{p}/notes/{n}/attachments", PROJECT, NOTE)
                        .file(new MockMultipartFile("file", "plan.pdf", "application/pdf", new byte[]{1, 2, 3})))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.attachments[0].name").value("plan.pdf"));
    }

    @Test
    void aFormWithoutAFileOrWithAnOversizedOneIsRefused() throws Exception {
        mvc.perform(multipart("/api/projects/{p}/notes/{n}/attachments", PROJECT, NOTE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Aucun fichier reçu, ou le fichier est vide."));

        when(noteService.attach(eq(ME), eq(PROJECT), eq(NOTE), any()))
                .thenThrow(new MaxUploadSizeExceededException(10));
        mvc.perform(multipart("/api/projects/{p}/notes/{n}/attachments", PROJECT, NOTE)
                        .file(new MockMultipartFile("file", "gros.pdf", "application/pdf", new byte[]{1})))
                .andExpect(status().isPayloadTooLarge());
    }

    @Test
    void aDocumentIsDownloadedAsBareBytesNeverAsAPage() throws Exception {
        Path stored = Files.write(disk.resolve("k"), "<html>".getBytes());
        when(noteService.download(ME, PROJECT, NOTE, FILE))
                .thenReturn(new NoteService.AttachmentFile("compte rendu é.pdf", "application/pdf", 6, stored));

        mvc.perform(get("/api/projects/{p}/notes/{n}/attachments/{a}", PROJECT, NOTE, FILE))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/octet-stream"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("attachment")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("filename*=UTF-8''compte%20rendu%20%C3%A9.pdf")))
                .andExpect(content().bytes("<html>".getBytes()));
    }

    @Test
    void aPictureKeepsItsTypeForThePreview() throws Exception {
        Path stored = Files.write(disk.resolve("p"), new byte[]{1});
        when(noteService.download(ME, PROJECT, NOTE, FILE))
                .thenReturn(new NoteService.AttachmentFile("photo.png", "image/png", 1, stored));

        mvc.perform(get("/api/projects/{p}/notes/{n}/attachments/{a}", PROJECT, NOTE, FILE))
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("attachment")));
    }

    @Test
    void aFileMissingFromTheDiskIsNotFound() throws Exception {
        when(noteService.download(ME, PROJECT, NOTE, FILE))
                .thenReturn(new NoteService.AttachmentFile("x.pdf", "application/pdf", 1, disk.resolve("gone")));

        mvc.perform(get("/api/projects/{p}/notes/{n}/attachments/{a}", PROJECT, NOTE, FILE))
                .andExpect(status().isNotFound());
    }

    @Test
    void refusalsFromTheServiceKeepTheirStatus() throws Exception {
        when(noteService.list(ME, PROJECT)).thenThrow(new ApiException(HttpStatus.FORBIDDEN, "error.project.noAccess"));

        mvc.perform(get("/api/projects/{p}/notes", PROJECT)).andExpect(status().isForbidden());
    }
}
