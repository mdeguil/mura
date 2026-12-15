package io.mura.note;

import io.mura.common.exception.ApiException;
import io.mura.member.User;
import io.mura.note.dto.NoteRequest;
import io.mura.note.dto.NoteResponse;
import io.mura.project.Project;
import io.mura.project.ProjectAccessGuard;
import io.mura.project.ProjectMemberRepository;
import io.mura.project.ProjectRepository;
import io.mura.project.ProjectRole;
import io.mura.support.Fixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NoteServiceTest {

    @Mock
    private ProjectNoteRepository noteRepository;
    @Mock
    private NoteAttachmentRepository attachmentRepository;
    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private ProjectMemberRepository projectMemberRepository;

    @TempDir
    Path uploads;

    private AttachmentStorage storage;
    private NoteService service;
    private User alice;
    private User mallory;
    private Project project;
    private ProjectNote note;

    @BeforeEach
    void setUp() {
        alice = Fixtures.user("alice");
        mallory = Fixtures.user("mallory");
        project = Fixtures.project("Refonte", alice);
        storage = new AttachmentStorage(uploads.toString());
        service = new NoteService(noteRepository, attachmentRepository,
                new ProjectAccessGuard(projectRepository, projectMemberRepository), storage, 1);

        when(projectRepository.existsById(project.getId())).thenReturn(true);
        when(projectMemberRepository.findByProjectIdAndUserId(project.getId(), alice.getId()))
                .thenReturn(Optional.of(Fixtures.member(project, alice, ProjectRole.OWNER)));
        when(projectMemberRepository.findByProjectIdAndUserId(project.getId(), mallory.getId()))
                .thenReturn(Optional.empty());

        note = new ProjectNote();
        note.setId(UUID.randomUUID());
        note.setProject(project);
        note.setAuthor(alice);
        note.setTitle("Compte rendu");
        when(noteRepository.findByIdAndProjectId(any(), any())).thenAnswer(call ->
                note.getId().equals(call.getArgument(0)) && project.getId().equals(call.getArgument(1))
                        ? Optional.of(note) : Optional.empty());
        when(noteRepository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(noteRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    }

    private static void assertStatus(Throwable thrown, HttpStatus status) {
        assertThat(thrown).isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus()).isEqualTo(status));
    }

    private static MockMultipartFile file(String name, int bytes) {
        return new MockMultipartFile("file", name, "application/x-whatever", new byte[bytes]);
    }

    @Test
    void outsidersSeeNothing() {
        assertStatus(catchThrowable(() -> service.list(mallory.getId(), project.getId())), HttpStatus.FORBIDDEN);
        assertStatus(catchThrowable(() -> service.attach(mallory.getId(), project.getId(), note.getId(),
                file("plan.pdf", 10))), HttpStatus.FORBIDDEN);
        assertThat(uploads).isEmptyDirectory();
    }

    @Test
    void aNoteIsWrittenByTheCallerWithItsTextTrimmedOrLeftOut() {
        NoteResponse created = service.create(alice.getId(), project.getId(), new NoteRequest("  Idées  ", "   "));

        assertThat(created.title()).isEqualTo("Idées");
        assertThat(created.content()).isNull();
        assertThat(created.author().username()).isEqualTo("alice");
    }

    @Test
    void aNoteOfAnotherProjectIsNotFound() {
        UUID elsewhere = UUID.randomUUID();
        when(projectRepository.existsById(elsewhere)).thenReturn(true);
        when(projectMemberRepository.findByProjectIdAndUserId(elsewhere, alice.getId()))
                .thenReturn(Optional.of(Fixtures.member(project, alice, ProjectRole.MEMBER)));

        assertStatus(catchThrowable(() -> service.update(alice.getId(), elsewhere, note.getId(),
                new NoteRequest("x", null))), HttpStatus.NOT_FOUND);
    }

    @Test
    void anAcceptedFileIsStoredUnderARandomKeyAndTypedByTheServer() throws Exception {
        MockMultipartFile sent = new MockMultipartFile("file", "../../etc/Photo.JPG", "text/html",
                "pixels".getBytes(StandardCharsets.UTF_8));

        NoteResponse answer = service.attach(alice.getId(), project.getId(), note.getId(), sent);

        assertThat(answer.attachments()).singleElement().satisfies(a -> {
            assertThat(a.name()).isEqualTo("Photo.JPG");
            assertThat(a.contentType()).isEqualTo("image/jpeg");
            assertThat(a.image()).isTrue();
            assertThat(a.sizeBytes()).isEqualTo(6);
        });
        NoteAttachment stored = note.getAttachments().get(0);
        assertThat(stored.getStorageKey()).matches("[0-9a-f]{32}");
        assertThat(stored.getUploadedBy()).isEqualTo(alice);
        Path onDisk = uploads.resolve(project.getId().toString()).resolve(stored.getStorageKey());
        assertThat(Files.readString(onDisk)).isEqualTo("pixels");
    }

    @Test
    void scriptsPagesAndUnknownKindsAreRefused() {
        for (String name : List.of("dessin.svg", "page.html", "outil.exe", "sans-extension", "image.png.html")) {
            assertStatus(catchThrowable(() -> service.attach(alice.getId(), project.getId(), note.getId(),
                    file(name, 10))), HttpStatus.BAD_REQUEST);
        }
        assertThat(note.getAttachments()).isEmpty();
    }

    @Test
    void anEmptyOrTooHeavyFileIsRefused() {
        assertStatus(catchThrowable(() -> service.attach(alice.getId(), project.getId(), note.getId(),
                file("vide.pdf", 0))), HttpStatus.BAD_REQUEST);
        assertStatus(catchThrowable(() -> service.attach(alice.getId(), project.getId(), note.getId(),
                file("gros.pdf", (int) NoteService.MAX_FILE_BYTES + 1))), HttpStatus.PAYLOAD_TOO_LARGE);
    }

    @Test
    void aProjectCannotGoPastItsShareOfTheDisk() {
        when(attachmentRepository.totalBytesForProject(project.getId())).thenReturn(1024L * 1024 - 5);

        assertStatus(catchThrowable(() -> service.attach(alice.getId(), project.getId(), note.getId(),
                file("plan.pdf", 6))), HttpStatus.PAYLOAD_TOO_LARGE);
        assertThat(uploads).isEmptyDirectory();
    }

    @Test
    void detachingAndDeletingRemoveTheFiles() {
        service.attach(alice.getId(), project.getId(), note.getId(), file("a.pdf", 3));
        service.attach(alice.getId(), project.getId(), note.getId(), file("b.txt", 3));
        note.getAttachments().forEach(a -> a.setId(UUID.randomUUID()));
        Path folder = uploads.resolve(project.getId().toString());
        NoteAttachment first = note.getAttachments().get(0);

        NoteResponse answer = service.detach(alice.getId(), project.getId(), note.getId(), first.getId());

        assertThat(answer.attachments()).extracting("name").containsExactly("b.txt");
        assertThat(folder.resolve(first.getStorageKey())).doesNotExist();

        service.delete(alice.getId(), project.getId(), note.getId());

        verify(noteRepository).delete(note);
        assertThat(folder).isEmptyDirectory();
    }

    @Test
    void anUnknownAttachmentIsNotFound() {
        assertStatus(catchThrowable(() -> service.download(alice.getId(), project.getId(), note.getId(),
                UUID.randomUUID())), HttpStatus.NOT_FOUND);
        verify(noteRepository, never()).delete(any());
    }

    @Test
    void namesAreKeptReadableAndShort() {
        assertThat(NoteService.cleanName("C:\\Users\\a\\devis.pdf")).isEqualTo("devis.pdf");
        assertThat(NoteService.cleanName("..")).isEqualTo("fichier");
        assertThat(NoteService.cleanName(null)).isEqualTo("fichier");
        assertThat(NoteService.cleanName("a\u0000b.txt")).isEqualTo("ab.txt");
        String longName = NoteService.cleanName("x".repeat(300) + ".pdf");
        assertThat(longName).hasSize(255).endsWith(".pdf");
    }
}
