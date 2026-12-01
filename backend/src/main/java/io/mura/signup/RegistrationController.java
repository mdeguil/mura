package io.mura.signup;

import io.mura.signup.dto.InvitationPreview;
import io.mura.signup.dto.RegistrationInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import jakarta.validation.Valid;
import io.mura.signup.dto.ReadInvitationRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * What the sign-up page reads before it shows its form, under
 * {@code /api/auth/registration}. Open to anyone.
 */
@RestController
@RequestMapping("/api/auth/registration")
@RequiredArgsConstructor
public class RegistrationController {

    private final SignupInvitationService service;

    /**
     * {@code GET /api/auth/registration}: whether anyone may register.
     *
     * @return 200 with the mode, {@code OPEN} or {@code INVITATION}
     */
    @GetMapping
    public ResponseEntity<RegistrationInfo> info() {
        return ResponseEntity.ok(service.info());
    }

    /**
     * {@code POST /api/auth/registration/invitation}: the address an
     * invitation link is for. A POST so the link's secret travels in the
     * body, out of the access logs that keep every URL.
     *
     * @param request the link's value
     * @return 200 with the address and when the link stops working
     * @see SignupInvitationService#preview(String)
     */
    @PostMapping("/invitation")
    public ResponseEntity<InvitationPreview> preview(@Valid @RequestBody ReadInvitationRequest request) {
        return ResponseEntity.ok(service.preview(request.token()));
    }
}
