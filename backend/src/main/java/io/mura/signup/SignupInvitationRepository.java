package io.mura.signup;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

/** The invitations to create an account. */
public interface SignupInvitationRepository extends JpaRepository<SignupInvitation, UUID> {

    /**
     * Every invitation, with who sent it and the account it made.
     *
     * @return the invitations, newest first
     */
    @Query("""
            select i from SignupInvitation i
            left join fetch i.invitedBy
            left join fetch i.user
            order by i.createdAt desc
            """)
    List<SignupInvitation> findAllNewestFirst();

    /**
     * The invitations for an address not used yet, expired or not.
     *
     * @param email the address, lowercased
     * @return those invitations
     */
    List<SignupInvitation> findAllByEmailAndUsedAtIsNull(String email);
}
