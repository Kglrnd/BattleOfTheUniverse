package de.kugi.dev.battleoftheuniverse.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface InviteTokenRepository extends JpaRepository<InviteToken, Long> {

    Optional<InviteToken> findByTokenHash(String tokenHash);

    @Modifying(flushAutomatically = true)
    @Query("delete from InviteToken t where t.userId = :userId")
    void deleteByUserId(@Param("userId") Long userId);
}
