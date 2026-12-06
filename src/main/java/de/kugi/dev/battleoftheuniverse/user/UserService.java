package de.kugi.dev.battleoftheuniverse.user;

import de.kugi.dev.battleoftheuniverse.user.dto.AdminUserView;
import de.kugi.dev.battleoftheuniverse.user.dto.RegisterRequest;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;
    private final UserMapper userMapper;
    private final AppSettingsService appSettingsService;

    /** Convenience for callers outside this module, which can't see the {@code dto} package. */
    @Transactional
    public UserView register(String username, String email, String password) {
        return register(new RegisterRequest(username, email, password, null));
    }

    @Transactional
    public UserView register(RegisterRequest request) {
        if (!appSettingsService.isRegistrationEnabled()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Registration is currently disabled");
        }
        if (userRepository.existsByUsername(request.username())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already taken");
        }
        if (userRepository.existsByEmail(request.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }

        return createAccount(request.username(), request.email(), request.password(), Role.PLAYER, request.preferredLanguage());
    }

    /**
     * Creates an account and publishes {@link UserRegistered} (so it gets a starter planet like any
     * self-registered player), without the registration-enabled/duplicate checks of {@link #register}:
     * for trusted, server-side callers such as {@link AccountBootstrap}, which check for themselves.
     */
    @Transactional
    UserView createAccount(String username, String email, String password, Role role, @Nullable String preferredLanguage) {
        User user = new User(username, email, passwordEncoder.encode(password));
        user.setRole(role);
        if (preferredLanguage != null) {
            user.setPreferredLanguage(preferredLanguage);
        }
        user = userRepository.save(user);

        events.publishEvent(new UserRegistered(user.getId(), user.getUsername()));

        return userMapper.toView(user);
    }

    /**
     * Lets a logged-in user change their own password. Requires the current password, so a
     * hijacked/unattended session alone can't lock the owner out of their account.
     */
    @Transactional
    public void changePassword(Long userId, String currentPassword, String newPassword) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            // 400 rather than 401: the session itself is fine, and a 401 would make the frontend log the user out.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    @Transactional
    public UserView updatePreferredLanguage(Long userId, String language) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        user.setPreferredLanguage(language);
        userRepository.save(user);
        return userMapper.toView(user);
    }

    public List<AdminUserView> listAll() {
        return userRepository.findAll().stream().map(userMapper::toAdminView).toList();
    }

    @Transactional
    public AdminUserView changeRole(Long userId, Role role) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        user.setRole(role);
        userRepository.save(user);
        return userMapper.toAdminView(user);
    }

    /** Deactivating flips {@link User#isActive()} to false, which Spring Security's {@code isEnabled()} then rejects at login - an active session isn't forcibly killed, but the account can't log in again. */
    @Transactional
    public AdminUserView setActive(Long userId, boolean active) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        user.setActive(active);
        userRepository.save(user);
        return userMapper.toAdminView(user);
    }
}
