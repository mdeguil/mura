package io.mura.signup;

import io.mura.common.exception.ApiException;
import io.mura.signup.dto.CreateSignupInvitationRequest;
import io.mura.signup.dto.InvitationPreview;
import io.mura.signup.dto.RegistrationInfo;
import io.mura.signup.dto.SignupInvitationResponse;
import io.mura.support.ControllerTestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class SignupInvitationControllersTest extends ControllerTestSupport {

    @Mock
    private SignupInvitationService service;

    private final SignupInvitationResponse carol = new SignupInvitationResponse(
            UUID.randomUUID(), "carol@mura.test", SignupInvitationStatus.PENDING, "root",
            Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2026-12-15T00:00:00Z"), null, null);

    @Test
    void theSignUpPageReadsTheMode() throws Exception {
        mount(new RegistrationController(service));
        when(service.info()).thenReturn(new RegistrationInfo(RegistrationMode.INVITATION));

        mvc.perform(get("/api/auth/registration"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("INVITATION"));
    }

    @Test
    void theSignUpPageReadsTheInvitedAddress() throws Exception {
        mount(new RegistrationController(service));
        when(service.preview("id.secret"))
                .thenReturn(new InvitationPreview("carol@mura.test", Instant.parse("2026-12-15T00:00:00Z")));

        mvc.perform(withJson(post("/api/auth/registration/invitation"), Map.of("token", "id.secret")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("carol@mura.test"));
    }

    @Test
    void aDeadLinkAnswers410() throws Exception {
        mount(new RegistrationController(service));
        when(service.preview("id.secret")).thenThrow(new ApiException(HttpStatus.GONE, "error.signup.invalidLink"));

        mvc.perform(withJson(post("/api/auth/registration/invitation"), Map.of("token", "id.secret")))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void anEmptyLinkIsRefusedBeforeTheService() throws Exception {
        mount(new RegistrationController(service));

        mvc.perform(withJson(post("/api/auth/registration/invitation"), Map.of("token", "")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void administratorsListInvitations() throws Exception {
        mount(new SignupInvitationController(service));
        when(service.list(ME)).thenReturn(List.of(carol));

        mvc.perform(get("/api/admin/signup-invitations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("carol@mura.test"))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[0].invitedBy").value("root"));
    }

    @Test
    void invitingAnswers201() throws Exception {
        mount(new SignupInvitationController(service));
        when(service.invite(any(), any(CreateSignupInvitationRequest.class))).thenReturn(carol);

        mvc.perform(withJson(post("/api/admin/signup-invitations"), Map.of("email", " Carol@Mura.test ")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("carol@mura.test"));
        verify(service).invite(ME, new CreateSignupInvitationRequest("carol@mura.test"));
    }

    @Test
    void invitingAnInvalidAddressIsRefusedBeforeTheService() throws Exception {
        mount(new SignupInvitationController(service));

        mvc.perform(withJson(post("/api/admin/signup-invitations"), Map.of("email", "not an address")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void cancellingAnswers204AndAUsedOne409() throws Exception {
        mount(new SignupInvitationController(service));
        UUID used = UUID.randomUUID();
        lenient().doThrow(new ApiException(HttpStatus.CONFLICT, "error.signup.alreadyUsed")).when(service).cancel(ME, used);

        mvc.perform(delete("/api/admin/signup-invitations/" + carol.id()))
                .andExpect(status().isNoContent());
        verify(service).cancel(ME, carol.id());
        mvc.perform(delete("/api/admin/signup-invitations/" + used))
                .andExpect(status().isConflict());
    }
}
