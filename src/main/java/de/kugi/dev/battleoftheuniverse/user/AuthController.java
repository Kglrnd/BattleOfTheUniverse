package de.kugi.dev.battleoftheuniverse.user;

import de.kugi.dev.battleoftheuniverse.user.dto.AppSettingsView;
import de.kugi.dev.battleoftheuniverse.user.dto.ChangePasswordRequest;
import de.kugi.dev.battleoftheuniverse.user.dto.InviteView;
import de.kugi.dev.battleoftheuniverse.user.dto.RedeemInviteRequest;
import de.kugi.dev.battleoftheuniverse.user.dto.RegisterRequest;
import de.kugi.dev.battleoftheuniverse.user.dto.UpdateLanguageRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Login/logout themselves are handled declaratively by Spring Security's form-login and
 * logout filters (see {@code SecurityConfig}), which intercept
 * {@code /api/auth/login} and {@code /api/auth/logout} before they ever reach a
 * controller. This class only covers registration and the "who am I" check.
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
    private final UserMapper userMapper;
    private final AppSettingsService appSettingsService;
    private final InviteService inviteService;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserView register(@Valid @RequestBody RegisterRequest request) {
        return userService.register(request);
    }

    /** Lets the register page pre-emptively hide the form instead of letting the user fill it out only to hit a 403. */
    @GetMapping("/registration-status")
    public AppSettingsView registrationStatus() {
        return new AppSettingsView(appSettingsService.isRegistrationEnabled());
    }

    /** Public: whose account a one-time invite link is for (404 if invalid, expired or already used). */
    @GetMapping("/invite/{token}")
    public InviteView invite(@PathVariable String token) {
        return new InviteView(inviteService.userFor(token).getUsername());
    }

    /** Public: sets the account's password and consumes the link; the client then logs in normally. */
    @PostMapping("/invite/{token}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void redeemInvite(@PathVariable String token, @Valid @RequestBody RedeemInviteRequest request) {
        inviteService.redeem(token, request.password());
    }

    @GetMapping("/me")
    public UserView me(@AuthenticationPrincipal AppUserPrincipal principal) {
        return userMapper.toView(principal);
    }

    @PatchMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal AppUserPrincipal principal, @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(principal.getId(), request.currentPassword(), request.newPassword());
    }

    @PatchMapping("/me/language")
    public UserView updateLanguage(@AuthenticationPrincipal AppUserPrincipal principal, @Valid @RequestBody UpdateLanguageRequest request) {
        return userService.updatePreferredLanguage(principal.getId(), request.language());
    }
}
