package de.kugi.dev.battleoftheuniverse.user;

import de.kugi.dev.battleoftheuniverse.user.dto.InviteLinkView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InviteServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");

    @Mock
    private InviteTokenRepository inviteTokenRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;

    private InviteService service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new InviteService(inviteTokenRepository, userRepository, passwordEncoder, Duration.ofDays(1),
                Clock.fixed(NOW, ZoneOffset.UTC));
        user = new User("deadlysilence", "ds@example.org", "old-hash");
        user.setId(7L);
    }

    @Test
    void issueStoresOnlyTheHashReplacesPendingLinksAndExpiresAfterOneDay() {
        when(userRepository.existsById(7L)).thenReturn(true);

        InviteLinkView link = service.issue(7L);

        assertThat(link.expiresAt()).isEqualTo(NOW.plus(Duration.ofDays(1)));
        assertThat(link.token()).hasSizeGreaterThanOrEqualTo(40);
        verify(inviteTokenRepository).deleteByUserId(7L);
        ArgumentCaptor<InviteToken> saved = ArgumentCaptor.forClass(InviteToken.class);
        verify(inviteTokenRepository).save(saved.capture());
        assertThat(saved.getValue().getTokenHash()).isEqualTo(InviteService.hash(link.token())).isNotEqualTo(link.token());
        assertThat(service.issue(7L).token()).as("tokens are random").isNotEqualTo(link.token());
    }

    @Test
    void issueRejectsUnknownUsers() {
        when(userRepository.existsById(99L)).thenReturn(false);

        assertThatThrownBy(() -> service.issue(99L)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void redeemSetsThePasswordAndConsumesTheLink() {
        stubToken("tok", NOW.plusSeconds(60));
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("new-password-1")).thenReturn("new-hash");

        service.redeem("tok", "new-password-1");

        assertThat(user.getPasswordHash()).isEqualTo("new-hash");
        verify(userRepository).save(user);
        verify(inviteTokenRepository).deleteByUserId(7L);
    }

    @Test
    void expiredLinksAreInvalid() {
        stubToken("tok", NOW);

        assertThatThrownBy(() -> service.userFor("tok"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining(InviteService.INVALID_MESSAGE);
    }

    @Test
    void linksForDeactivatedAccountsAreInvalid() {
        stubToken("tok", NOW.plusSeconds(60));
        user.setActive(false);
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.redeem("tok", "new-password-1")).isInstanceOf(ResponseStatusException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void unknownTokensAreInvalid() {
        when(inviteTokenRepository.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.userFor("nope")).isInstanceOf(ResponseStatusException.class);
    }

    private void stubToken(String token, Instant expiresAt) {
        InviteToken invite = new InviteToken(7L, InviteService.hash(token), expiresAt, NOW.minusSeconds(10));
        when(inviteTokenRepository.findByTokenHash(InviteService.hash(token))).thenReturn(Optional.of(invite));
    }
}
