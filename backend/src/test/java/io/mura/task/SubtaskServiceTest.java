package io.mura.task;

import io.mura.common.exception.ApiException;
import io.mura.member.User;
import io.mura.project.Project;
import io.mura.project.ProjectAccessGuard;
import io.mura.project.ProjectMemberRepository;
import io.mura.project.ProjectRepository;
import io.mura.project.ProjectRole;
import io.mura.support.Fixtures;
import io.mura.task.dto.CreateSubtaskRequest;
import io.mura.task.dto.ReorderSubtasksRequest;
import io.mura.task.dto.SubtaskResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubtaskServiceTest {

    @Mock
    private SubtaskRepository subtaskRepository;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private ProjectMemberRepository projectMemberRepository;

    private SubtaskService service;

    private User alice;
    private Project project;
    private Task task;

    @BeforeEach
    void setUp() {
        alice = Fixtures.user("alice");
        project = Fixtures.project("Refonte", alice);
        task = Fixtures.task(project, "Maquettes", TaskStatus.EN_COURS);
        service = new SubtaskService(subtaskRepository, taskRepository,
                new ProjectAccessGuard(projectRepository, projectMemberRepository));
    }

    private void aliceReachesTheTask() {
        when(projectRepository.existsById(project.getId())).thenReturn(true);
        when(projectMemberRepository.findByProjectIdAndUserId(project.getId(), alice.getId()))
                .thenReturn(Optional.of(Fixtures.member(project, alice, ProjectRole.MEMBER)));
        when(taskRepository.findById(task.getId())).thenReturn(Optional.of(task));
    }

    @Test
    void createAddsAnOpenSubtaskAtTheEndOfTheList() {
        aliceReachesTheTask();
        Fixtures.subtask(task, "Esquisser", true);

        var updated = service.create(alice.getId(), project.getId(), task.getId(), new CreateSubtaskRequest("Relire"));

        assertThat(updated.subtasks()).extracting(SubtaskResponse::name).containsExactly("Esquisser", "Relire");
        assertThat(updated.subtasks().get(1).done()).isFalse();
        assertThat(task.getSubtasks().get(1).getPosition()).isEqualTo(1);
        verify(subtaskRepository).save(any(Subtask.class));
    }

    @Test
    void addingASubtaskToAFinishedTaskSendsItBackToEnCours() {
        task.setStatus(TaskStatus.TERMINE);
        aliceReachesTheTask();

        var updated = service.create(alice.getId(), project.getId(), task.getId(), new CreateSubtaskRequest("Oubli"));

        assertThat(updated.status()).isEqualTo(TaskStatus.EN_COURS);
        assertThat(task.getStatusHistory()).singleElement().satisfies(change -> {
            assertThat(change.getFromStatus()).isEqualTo(TaskStatus.TERMINE);
            assertThat(change.getToStatus()).isEqualTo(TaskStatus.EN_COURS);
        });
    }

    @Test
    void toggleFlipsDoneBothWays() {
        aliceReachesTheTask();
        Subtask subtask = Fixtures.subtask(task, "Relire", false);

        assertThat(service.toggle(alice.getId(), project.getId(), task.getId(), subtask.getId()).subtasks().get(0).done())
                .isTrue();
        assertThat(service.toggle(alice.getId(), project.getId(), task.getId(), subtask.getId()).subtasks().get(0).done())
                .isFalse();
        assertThat(task.getStatus()).isEqualTo(TaskStatus.EN_COURS);
    }

    @Test
    void reopeningASubtaskOfAFinishedTaskSendsItBackToEnCours() {
        task.setStatus(TaskStatus.TERMINE);
        aliceReachesTheTask();
        Subtask subtask = Fixtures.subtask(task, "Relire", true);

        var updated = service.toggle(alice.getId(), project.getId(), task.getId(), subtask.getId());

        assertThat(updated.status()).isEqualTo(TaskStatus.EN_COURS);
    }

    @Test
    void renameChangesOnlyTheName() {
        aliceReachesTheTask();
        Subtask subtask = Fixtures.subtask(task, "Relire", true);

        var updated = service.rename(alice.getId(), project.getId(), task.getId(), subtask.getId(),
                new CreateSubtaskRequest("Relire la v2"));

        assertThat(updated.subtasks()).singleElement().satisfies(s -> {
            assertThat(s.name()).isEqualTo("Relire la v2");
            assertThat(s.done()).isTrue();
        });
    }

    @Test
    void reorderPutsTheSubtasksInTheOrderGiven() {
        aliceReachesTheTask();
        Subtask a = Fixtures.subtask(task, "A", false);
        Subtask b = Fixtures.subtask(task, "B", false);
        Subtask c = Fixtures.subtask(task, "C", false);

        var updated = service.reorder(alice.getId(), project.getId(), task.getId(),
                new ReorderSubtasksRequest(List.of(c.getId(), a.getId(), b.getId())));

        assertThat(updated.subtasks()).extracting(SubtaskResponse::name).containsExactly("C", "A", "B");
        assertThat(c.getPosition()).isZero();
        assertThat(a.getPosition()).isEqualTo(1);
        assertThat(b.getPosition()).isEqualTo(2);
    }

    @Test
    void reorderRefusesAListThatIsNotExactlyTheTasksSubtasks() {
        aliceReachesTheTask();
        Subtask a = Fixtures.subtask(task, "A", false);
        Subtask b = Fixtures.subtask(task, "B", false);

        for (List<UUID> wrong : List.of(
                List.of(a.getId()),
                List.of(a.getId(), a.getId()),
                List.of(a.getId(), b.getId(), UUID.randomUUID()),
                List.of(a.getId(), UUID.randomUUID()))) {
            assertThatThrownBy(() -> service.reorder(alice.getId(), project.getId(), task.getId(),
                    new ReorderSubtasksRequest(wrong)))
                    .isInstanceOfSatisfying(ApiException.class,
                            e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));
        }
        assertThat(a.getPosition()).isZero();
        assertThat(b.getPosition()).isEqualTo(1);
    }

    @Test
    void aSubtaskOfAnotherTaskIsNotFound() {
        aliceReachesTheTask();
        Task other = Fixtures.task(project, "Autre", TaskStatus.A_FAIRE);
        Subtask foreign = Fixtures.subtask(other, "Ailleurs", false);

        assertThatThrownBy(() -> service.delete(alice.getId(), project.getId(), task.getId(), foreign.getId()))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThat(other.getSubtasks()).hasSize(1);
    }

    @Test
    void deleteRemovesTheSubtaskAndTheOthersMoveUp() {
        aliceReachesTheTask();
        Subtask first = Fixtures.subtask(task, "Relire", true);
        Subtask second = Fixtures.subtask(task, "Valider", false);

        var updated = service.delete(alice.getId(), project.getId(), task.getId(), first.getId());

        assertThat(updated.subtasks()).extracting(SubtaskResponse::name).containsExactly("Valider");
        assertThat(second.getPosition()).isZero();
    }

    @Test
    void aNonMemberIsRefused() {
        when(projectRepository.existsById(project.getId())).thenReturn(true);
        when(projectMemberRepository.findByProjectIdAndUserId(project.getId(), alice.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(alice.getId(), project.getId(), task.getId(), new CreateSubtaskRequest("x")))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void anUnknownProjectOrTaskIsNotFound() {
        when(projectRepository.existsById(project.getId())).thenReturn(false);
        assertThatThrownBy(() -> service.create(alice.getId(), project.getId(), task.getId(), new CreateSubtaskRequest("x")))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

        when(projectRepository.existsById(project.getId())).thenReturn(true);
        when(projectMemberRepository.findByProjectIdAndUserId(project.getId(), alice.getId()))
                .thenReturn(Optional.of(Fixtures.member(project, alice, ProjectRole.MEMBER)));
        UUID unknownTask = UUID.randomUUID();
        when(taskRepository.findById(unknownTask)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(alice.getId(), project.getId(), unknownTask, new CreateSubtaskRequest("x")))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }
}
