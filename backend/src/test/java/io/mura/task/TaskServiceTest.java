package io.mura.task;

import io.mura.common.exception.ApiException;
import io.mura.member.User;
import io.mura.member.UserRepository;
import io.mura.member.dto.UserResponse;
import io.mura.project.Project;
import io.mura.project.ProjectAccessGuard;
import io.mura.project.ProjectMemberRepository;
import io.mura.project.ProjectRepository;
import io.mura.project.ProjectRole;
import io.mura.support.Fixtures;
import io.mura.task.dto.CreateTaskRequest;
import io.mura.task.dto.TaskResponse;
import io.mura.task.dto.UpdateTaskRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock
    private TaskRepository taskRepository;
    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private ProjectMemberRepository projectMemberRepository;
    @Mock
    private UserRepository userRepository;

    private TaskService service;

    private User alice;
    private Project project;

    @BeforeEach
    void setUp() {
        alice = Fixtures.user("alice");
        project = Fixtures.project("Refonte", alice);
        service = new TaskService(taskRepository, new ProjectAccessGuard(projectRepository, projectMemberRepository),
                projectMemberRepository, userRepository);
    }

    private void aliceIsAMember() {
        when(projectRepository.existsById(project.getId())).thenReturn(true);
        when(projectMemberRepository.findByProjectIdAndUserId(project.getId(), alice.getId()))
                .thenReturn(Optional.of(Fixtures.member(project, alice, ProjectRole.MEMBER)));
    }

    private Task existing(TaskStatus status) {
        Task task = Fixtures.task(project, "Maquettes", status);
        when(taskRepository.findById(task.getId())).thenReturn(Optional.of(task));
        return task;
    }

    private UpdateTaskRequest update(TaskStatus status) {
        return new UpdateTaskRequest("Maquettes", null, status, TaskPriority.NORMALE,
                LocalDate.parse("2026-03-01"), LocalDate.parse("2026-03-10"), null);
    }

    @Test
    void createStartsAtAFaireAndRecordsTheFirstStatus() {
        aliceIsAMember();

        TaskResponse created = service.create(alice.getId(), project.getId(), new CreateTaskRequest(
                "Maquettes", null, null, null, LocalDate.parse("2026-03-01"), LocalDate.parse("2026-03-10"), null));

        assertThat(created.status()).isEqualTo(TaskStatus.A_FAIRE);
        assertThat(created.priority()).isEqualTo(TaskPriority.NORMALE);
        assertThat(created.statusHistory()).singleElement().satisfies(change -> {
            assertThat(change.fromStatus()).isNull();
            assertThat(change.toStatus()).isEqualTo(TaskStatus.A_FAIRE);
            assertThat(change.changedAt()).isNotNull();
        });
        verify(taskRepository).save(any(Task.class));
    }

    @Test
    void createAssignsOnlyAMemberOfTheProject() {
        aliceIsAMember();
        UUID outsider = UUID.randomUUID();
        when(projectMemberRepository.existsByProjectIdAndUserId(project.getId(), outsider)).thenReturn(false);

        assertThatThrownBy(() -> service.create(alice.getId(), project.getId(), new CreateTaskRequest(
                "Maquettes", null, null, null, LocalDate.parse("2026-03-01"), LocalDate.parse("2026-03-10"), List.of(outsider))))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));
        verify(taskRepository, never()).save(any());
    }

    @Test
    void createPutsSeveralMembersInChargeSortedByName() {
        aliceIsAMember();
        User bob = Fixtures.user("bob");
        when(projectMemberRepository.existsByProjectIdAndUserId(eq(project.getId()), any())).thenReturn(true);
        when(userRepository.findAllById(any())).thenReturn(List.of(bob, alice));

        TaskResponse created = service.create(alice.getId(), project.getId(), new CreateTaskRequest(
                "Maquettes", null, TaskStatus.EN_COURS, TaskPriority.URGENTE, LocalDate.parse("2026-03-01"),
                LocalDate.parse("2026-03-10"), List.of(bob.getId(), alice.getId(), bob.getId())));

        assertThat(created.assignees()).extracting(UserResponse::username).containsExactly("alice", "bob");
        assertThat(created.status()).isEqualTo(TaskStatus.EN_COURS);
        assertThat(created.priority()).isEqualTo(TaskPriority.URGENTE);
    }

    @Test
    void oneOutsiderAmongThePeopleInChargeRefusesTheWholeChange() {
        aliceIsAMember();
        Task task = existing(TaskStatus.A_FAIRE);
        task.getAssignees().add(alice);
        UUID outsider = UUID.randomUUID();
        when(projectMemberRepository.existsByProjectIdAndUserId(project.getId(), alice.getId())).thenReturn(true);
        when(projectMemberRepository.existsByProjectIdAndUserId(project.getId(), outsider)).thenReturn(false);

        assertThatThrownBy(() -> service.update(alice.getId(), project.getId(), task.getId(), new UpdateTaskRequest(
                "Maquettes", null, TaskStatus.A_FAIRE, TaskPriority.NORMALE,
                LocalDate.parse("2026-03-01"), LocalDate.parse("2026-03-10"), List.of(alice.getId(), outsider))))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));
        assertThat(task.getAssignees()).containsExactly(alice);
    }

    @Test
    void anEmptyListLeavesTheTaskToNobody() {
        aliceIsAMember();
        Task task = existing(TaskStatus.A_FAIRE);
        task.getAssignees().add(alice);

        TaskResponse updated = service.update(alice.getId(), project.getId(), task.getId(), update(TaskStatus.A_FAIRE));

        assertThat(updated.assignees()).isEmpty();
    }

    @Test
    void someoneOutsideTheProjectCannotReachItsTasks() {
        when(projectRepository.existsById(project.getId())).thenReturn(true);
        when(projectMemberRepository.findByProjectIdAndUserId(project.getId(), alice.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.listForProject(alice.getId(), project.getId()))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void anUnknownProjectIsNotFound() {
        when(projectRepository.existsById(project.getId())).thenReturn(false);

        assertThatThrownBy(() -> service.listForProject(alice.getId(), project.getId()))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void listsAskForTheRightSideOfTheArchive() {
        aliceIsAMember();
        when(taskRepository.findAllForProject(project.getId(), false)).thenReturn(List.of());
        when(taskRepository.findAllForProject(project.getId(), true))
                .thenReturn(List.of(Fixtures.task(project, "Vieux lot", TaskStatus.TERMINE)));

        assertThat(service.listForProject(alice.getId(), project.getId())).isEmpty();
        assertThat(service.listArchivedForProject(alice.getId(), project.getId()))
                .extracting(TaskResponse::name).containsExactly("Vieux lot");
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "A_FAIRE, A_FAIRE",
            "A_FAIRE, EN_COURS",
            "A_FAIRE, TERMINE",
            "EN_COURS, A_FAIRE",
            "EN_COURS, TERMINE",
            "TERMINE, EN_COURS",
            "TERMINE, A_FAIRE",
            "TERMINE, TERMINE"
    })
    void aTaskMovesToAnyStatusBackIncluded(TaskStatus from, TaskStatus to) {
        aliceIsAMember();
        Task task = existing(from);

        assertThat(service.update(alice.getId(), project.getId(), task.getId(), update(to)).status()).isEqualTo(to);
    }

    @Test
    void goingBackIsRecordedInTheHistory() {
        aliceIsAMember();
        Task task = existing(TaskStatus.TERMINE);

        service.update(alice.getId(), project.getId(), task.getId(), update(TaskStatus.EN_COURS));

        assertThat(task.getStatusHistory()).singleElement().satisfies(change -> {
            assertThat(change.getFromStatus()).isEqualTo(TaskStatus.TERMINE);
            assertThat(change.getToStatus()).isEqualTo(TaskStatus.EN_COURS);
        });
    }

    @Test
    void anEditChangesTheNameTheDescriptionAndThePriority() {
        aliceIsAMember();
        Task task = existing(TaskStatus.A_FAIRE);

        TaskResponse updated = service.update(alice.getId(), project.getId(), task.getId(), new UpdateTaskRequest(
                "Maquettes v2", "Avec la charte", TaskStatus.A_FAIRE, TaskPriority.HAUTE,
                LocalDate.parse("2026-03-01"), LocalDate.parse("2026-03-10"), null));

        assertThat(updated.name()).isEqualTo("Maquettes v2");
        assertThat(updated.description()).isEqualTo("Avec la charte");
        assertThat(updated.priority()).isEqualTo(TaskPriority.HAUTE);
    }

    @Test
    void aTaskAlreadyFinishedWithAnOpenSubtaskCanStillBeEdited() {
        aliceIsAMember();
        Task task = existing(TaskStatus.TERMINE);
        Fixtures.subtask(task, "Oubliée", false);

        assertThat(service.update(alice.getId(), project.getId(), task.getId(), update(TaskStatus.TERMINE)).status())
                .isEqualTo(TaskStatus.TERMINE);
    }

    @Test
    void aStatusChangeIsRecordedButAPlainEditIsNot() {
        aliceIsAMember();
        Task task = existing(TaskStatus.A_FAIRE);

        service.update(alice.getId(), project.getId(), task.getId(), update(TaskStatus.A_FAIRE));
        assertThat(task.getStatusHistory()).isEmpty();

        service.update(alice.getId(), project.getId(), task.getId(), update(TaskStatus.EN_COURS));
        assertThat(task.getStatusHistory()).singleElement().satisfies(change -> {
            assertThat(change.getFromStatus()).isEqualTo(TaskStatus.A_FAIRE);
            assertThat(change.getToStatus()).isEqualTo(TaskStatus.EN_COURS);
        });
    }

    @Test
    void aTaskCannotBeFinishedWithOpenSubtasks() {
        aliceIsAMember();
        Task task = existing(TaskStatus.EN_COURS);
        Fixtures.subtask(task, "Relire", true);
        Fixtures.subtask(task, "Valider", false);

        assertThatThrownBy(() -> service.update(alice.getId(), project.getId(), task.getId(), update(TaskStatus.TERMINE)))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getMessage()).contains("sous-tâches"));
        assertThat(task.getStatus()).isEqualTo(TaskStatus.EN_COURS);
    }

    @Test
    void aTaskOfAnotherProjectIsNotFound() {
        aliceIsAMember();
        Task foreign = Fixtures.task(Fixtures.project("Autre", alice), "Ailleurs", TaskStatus.A_FAIRE);
        when(taskRepository.findById(foreign.getId())).thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> service.archive(alice.getId(), project.getId(), foreign.getId()))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void archiveAndRestoreFlipTheFlag() {
        aliceIsAMember();
        Task task = existing(TaskStatus.A_FAIRE);

        assertThat(service.archive(alice.getId(), project.getId(), task.getId()).archived()).isTrue();
        assertThat(service.restore(alice.getId(), project.getId(), task.getId()).archived()).isFalse();
    }

    @Test
    void onlyAnArchivedTaskCanBeDeleted() {
        aliceIsAMember();
        Task task = existing(TaskStatus.A_FAIRE);

        assertThatThrownBy(() -> service.delete(alice.getId(), project.getId(), task.getId()))
                .isInstanceOf(ApiException.class);
        verify(taskRepository, never()).delete(any());

        task.setArchived(true);
        service.delete(alice.getId(), project.getId(), task.getId());
        verify(taskRepository).delete(task);
    }

    @Test
    void unassignMemberClearsTheirTasksInThatProjectOnly() {
        service.unassignMember(project.getId(), alice.getId());

        verify(taskRepository).removeAssignee(project.getId(), alice.getId());
    }
}
