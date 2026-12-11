package com.shuklaji.apiaura.user.controller;

import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.response.PageResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.user.dto.request.AdminResetPasswordRequest;
import com.shuklaji.apiaura.user.dto.request.ChangePasswordRequest;
import com.shuklaji.apiaura.user.dto.request.CreateUserRequest;
import com.shuklaji.apiaura.user.dto.request.UpdateProfileRequest;
import com.shuklaji.apiaura.user.dto.request.UpdateUserRequest;
import com.shuklaji.apiaura.user.dto.response.UserResponse;
import com.shuklaji.apiaura.user.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * REST controller for self-service user profile operations and multi-tenant user CRUD.
 * Member role assignment endpoints are served by {@link com.shuklaji.apiaura.role.controller.RbacController}.
 */
@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserController {

    private static final String READ_USER_GUARD =
            "hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('user:read')";
    private static final String UPDATE_USER_GUARD =
            "hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('user:update')";

    private final UserService userService;

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<UserResponse> getMe() {
        return ApiResponse.success(userService.getCurrentProfile());
    }

    @PatchMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<UserResponse> updateMe(@Valid @RequestBody UpdateProfileRequest request) {
        return ApiResponse.success("Profile updated successfully", userService.updateCurrentProfile(request));
    }

    @PostMapping("/me/change-password")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> changeMyPassword(@Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(
                SecurityUtils.getCurrentUserId(),
                request.getCurrentPassword(),
                request.getNewPassword()
        );
        return ApiResponse.success("Password changed successfully");
    }

    @PostMapping("/{userId}/reset-password")
    @PreAuthorize(UPDATE_USER_GUARD)
    public ApiResponse<Void> resetPasswordByAdmin(
            @PathVariable UUID userId,
            @Valid @RequestBody AdminResetPasswordRequest request
    ) {
        userService.resetPasswordByAdmin(
                SecurityUtils.getCurrentUserId(),
                userId,
                request.getNewPassword()
        );
        return ApiResponse.success("User password reset successfully");
    }

    @GetMapping
    @PreAuthorize(READ_USER_GUARD)
    public ApiResponse<List<UserResponse>> getAll(
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(required = false) String search
    ) {
        return ApiResponse.success(userService.getAll(organizationId, status, search));
    }

    @GetMapping("/paged")
    @PreAuthorize(READ_USER_GUARD)
    public ApiResponse<PageResponse<UserResponse>> searchPaged(
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.success(userService.searchPaged(organizationId, status, search, page, size));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('user:create')")
    public ResponseEntity<ApiResponse<UserResponse>> create(@Valid @RequestBody CreateUserRequest request) {
        UserResponse created = userService.create(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("User created", created));
    }

    @GetMapping("/{userId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('user:read') or @rbacAccessGuard.isSelf(#userId)")
    public ApiResponse<UserResponse> getById(@PathVariable UUID userId) {
        return ApiResponse.success(userService.getById(userId));
    }

    @PatchMapping("/{userId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('user:update') or @rbacAccessGuard.isSelf(#userId)")
    public ApiResponse<UserResponse> update(
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserRequest request
    ) {
        return ApiResponse.success("User updated", userService.update(userId, request));
    }

    @PatchMapping("/{userId}/status")
    @PreAuthorize(UPDATE_USER_GUARD)
    public ApiResponse<UserResponse> updateStatus(
            @PathVariable UUID userId,
            @RequestParam UserStatus status
    ) {
        return ApiResponse.success("User status updated", userService.updateStatus(userId, status));
    }

    @DeleteMapping("/{userId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('user:delete')")
    public ApiResponse<Void> delete(@PathVariable UUID userId) {
        userService.delete(userId);
        return ApiResponse.success("User deleted");
    }
}
