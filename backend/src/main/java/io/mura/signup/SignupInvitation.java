package io.mura.signup;

import io.mura.member.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

/**
 * A link an administrator mailed so that one address can create an
 * account. Only a hash of its secret is kept. It works once, until it
 * expires; once used it stays, as the record of who let the account in.
 */
@Entity
@Table(name = "signup_invitations")
@Getter
@Setter
public class SignupInvitation {

    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @Column(nullable = false)
    private String email;

    @Column(name = "token_hash", nullable = false)
    private String tokenHash;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invited_by")
    private User invitedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    /**
     * Where the invitation stands.
     *
     * @param now the moment to judge by
     * @return used, expired or still pending
     */
    public SignupInvitationStatus statusAt(Instant now) {
        if (usedAt != null) {
            return SignupInvitationStatus.USED;
        }
        return expiresAt.isBefore(now) ? SignupInvitationStatus.EXPIRED : SignupInvitationStatus.PENDING;
    }
}
