package de.kugi.dev.battleoftheuniverse.user;

import de.kugi.dev.battleoftheuniverse.user.dto.AdminUserView;
import de.kugi.dev.battleoftheuniverse.user.dto.ChangeActiveRequest;
import de.kugi.dev.battleoftheuniverse.user.dto.ChangeRoleRequest;
import de.kugi.dev.battleoftheuniverse.user.dto.InviteLinkView;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasAnyRole('ADMIN','MODERATOR')")
@RequiredArgsConstructor
public class AdminUserController {

    private final UserService userService;
    private final InviteService inviteService;

    /**
     * Issues a one-time link that lets the user set a (new) password - for handing out an account
     * or as a password reset. Replaces any link still pending for that user; the current password
     * keeps working until the link is used.
     */
    @PostMapping("/{id}/invite")
    @PreAuthorize("hasRole('ADMIN')")
    public InviteLinkView invite(@PathVariable Long id) {
        return inviteService.issue(id);
    }

    @GetMapping
    public List<AdminUserView> list() {
        return userService.listAll();
    }

    @PatchMapping("/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminUserView changeRole(@PathVariable Long id, @Valid @RequestBody ChangeRoleRequest request,
                                     @AuthenticationPrincipal AppUserPrincipal principal) {
        if (id.equals(principal.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You cannot change your own role");
        }
        return userService.changeRole(id, request.role());
    }

    @PatchMapping("/{id}/active")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminUserView changeActive(@PathVariable Long id, @Valid @RequestBody ChangeActiveRequest request,
                                       @AuthenticationPrincipal AppUserPrincipal principal) {
        if (id.equals(principal.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You cannot deactivate your own account");
        }
        return userService.setActive(id, request.active());
    }
}
