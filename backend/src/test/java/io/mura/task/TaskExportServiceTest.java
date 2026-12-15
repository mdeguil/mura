package io.mura.task;

import io.mura.common.exception.ApiException;
import io.mura.member.User;
import io.mura.project.Project;
import io.mura.project.ProjectAccessGuard;
import io.mura.project.ProjectMemberRepository;
import io.mura.project.ProjectRepository;
import io.mura.project.ProjectRole;
import io.mura.support.Fixtures;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskExportServiceTest {

    @Mock
    private TaskRepository taskRepository;
    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private ProjectMemberRepository projectMemberRepository;

    private TaskExportService service;
    private User alice;
    private User bob;
    private Project project;

    @BeforeEach
    void setUp() {
        alice = Fixtures.user("alice");
        bob = Fixtures.user("bob");
        project = Fixtures.project("Refonte / site", alice);
        service = new TaskExportService(taskRepository, new ProjectAccessGuard(projectRepository, projectMemberRepository));
    }

    @AfterEach
    void resetLanguage() {
        LocaleContextHolder.resetLocaleContext();
    }

    private void aliceIsAMember() {
        when(projectRepository.existsById(project.getId())).thenReturn(true);
        when(projectMemberRepository.findByProjectIdAndUserId(project.getId(), alice.getId()))
                .thenReturn(Optional.of(Fixtures.member(project, alice, ProjectRole.MEMBER)));
    }

    private static Workbook read(byte[] bytes) throws IOException {
        return new XSSFWorkbook(new ByteArrayInputStream(bytes));
    }

    private static List<String> texts(Row row) {
        List<String> values = new ArrayList<>();
        row.forEach(cell -> values.add(cell.getCellType() == CellType.STRING ? cell.getStringCellValue() : "#"));
        return values;
    }

    @Test
    void writesEveryTaskAndItsSubtasksInFrench() throws IOException {
        aliceIsAMember();
        Task active = Fixtures.task(project, "=HYPERLINK(\"http://x\")", TaskStatus.TERMINE);
        active.setDescription("Avec la charte");
        active.setPriority(TaskPriority.URGENTE);
        active.setCreatedAt(Instant.parse("2026-02-20T10:00:00Z"));
        active.getAssignees().addAll(List.of(bob, alice));
        Fixtures.subtask(active, "Relire", true);
        Fixtures.subtask(active, "Valider", true);
        TaskStatusChange started = new TaskStatusChange();
        started.setToStatus(TaskStatus.EN_COURS);
        started.setChangedAt(Instant.parse("2026-03-02T10:00:00Z"));
        TaskStatusChange finished = new TaskStatusChange();
        finished.setToStatus(TaskStatus.TERMINE);
        finished.setChangedAt(Instant.parse("2026-03-09T10:00:00Z"));
        active.getStatusHistory().addAll(List.of(started, finished));
        Task archived = Fixtures.task(project, "Ancien lot", TaskStatus.A_FAIRE);
        archived.setArchived(true);
        when(taskRepository.findAllForProject(project.getId(), false)).thenReturn(List.of(active));
        when(taskRepository.findAllForProject(project.getId(), true)).thenReturn(List.of(archived));

        TaskExportService.ExportFile file = service.export(alice.getId(), project.getId());

        assertThat(file.fileName()).isEqualTo("Refonte-site-taches-" + LocalDate.now() + ".xlsx");
        try (Workbook workbook = read(file.content())) {
            Sheet tasks = workbook.getSheet("Tâches");
            assertThat(texts(tasks.getRow(0))).containsExactly(
                    "Nom", "Description", "Statut", "Priorité", "Début", "Fin", "Responsables",
                    "Sous-tâches faites", "Archivée", "Créée le", "Démarrée le", "Terminée le");

            Row first = tasks.getRow(1);
            assertThat(first.getCell(0).getCellType()).isEqualTo(CellType.STRING);
            assertThat(first.getCell(0).getStringCellValue()).isEqualTo("=HYPERLINK(\"http://x\")");
            assertThat(first.getCell(2).getStringCellValue()).isEqualTo("Terminé");
            assertThat(first.getCell(3).getStringCellValue()).isEqualTo("Urgente");
            assertThat(DateUtil.isCellDateFormatted(first.getCell(4))).isTrue();
            assertThat(first.getCell(4).getLocalDateTimeCellValue().toLocalDate()).isEqualTo(LocalDate.parse("2026-03-01"));
            assertThat(first.getCell(6).getStringCellValue()).isEqualTo("alice, bob");
            assertThat(first.getCell(7).getStringCellValue()).isEqualTo("2/2");
            assertThat(first.getCell(8).getStringCellValue()).isEqualTo("Non");
            assertThat(first.getCell(10).getLocalDateTimeCellValue().toLocalDate()).isEqualTo(LocalDate.parse("2026-03-02"));
            assertThat(first.getCell(11).getLocalDateTimeCellValue().toLocalDate()).isEqualTo(LocalDate.parse("2026-03-09"));

            Row second = tasks.getRow(2);
            assertThat(second.getCell(0).getStringCellValue()).isEqualTo("Ancien lot");
            assertThat(second.getCell(6)).isNull();
            assertThat(second.getCell(8).getStringCellValue()).isEqualTo("Oui");
            assertThat(second.getCell(11)).isNull();

            Sheet subtasks = workbook.getSheet("Sous-tâches");
            assertThat(texts(subtasks.getRow(0))).containsExactly("Tâche", "Sous-tâche", "Faite");
            assertThat(texts(subtasks.getRow(1))).containsExactly("=HYPERLINK(\"http://x\")", "Relire", "Oui");
            assertThat(subtasks.getLastRowNum()).isEqualTo(2);
        }
    }

    @Test
    void speaksTheReadersLanguage() throws IOException {
        aliceIsAMember();
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        when(taskRepository.findAllForProject(project.getId(), false))
                .thenReturn(List.of(Fixtures.task(project, "Mock-ups", TaskStatus.EN_COURS)));
        when(taskRepository.findAllForProject(project.getId(), true)).thenReturn(List.of());

        TaskExportService.ExportFile file = service.export(alice.getId(), project.getId());

        assertThat(file.fileName()).endsWith("-tasks-" + LocalDate.now() + ".xlsx");
        try (Workbook workbook = read(file.content())) {
            Sheet tasks = workbook.getSheet("Tasks");
            assertThat(tasks.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Name");
            assertThat(tasks.getRow(1).getCell(2).getStringCellValue()).isEqualTo("In progress");
            assertThat(tasks.getRow(1).getCell(3).getStringCellValue()).isEqualTo("Normal");
            assertThat(workbook.getSheet("Subtasks")).isNotNull();
        }
    }

    @Test
    void someoneOutsideTheProjectGetsNothing() {
        when(projectRepository.existsById(project.getId())).thenReturn(true);
        when(projectMemberRepository.findByProjectIdAndUserId(project.getId(), alice.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.export(alice.getId(), project.getId()))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }
}
