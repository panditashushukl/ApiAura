package com.shuklaji.apiaura.user.service;

import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.response.PageResponse;
import com.shuklaji.apiaura.user.dto.request.CreateUserRequest;
import com.shuklaji.apiaura.user.dto.request.UpdateProfileRequest;
import com.shuklaji.apiaura.user.dto.request.UpdateUserRequest;
import com.shuklaji.apiaura.user.dto.response.UserResponse;

import java.util.List;
import java.util.UUID;

/**
 * Modular service contract for user lifecycle, self-service profile management, and password operations.
 */
public interface UserService {

    UserResponse getCurrentProfile();

    UserResponse updateCurrentProfile(UpdateProfileRequest request);

    UserResponse create(CreateUserRequest request);

    UserResponse getById(UUID userId);

    UserResponse getByEmail(String email);

    List<UserResponse> getAll(UUID organizationId, UserStatus status, String search);

    PageResponse<UserResponse> searchPaged(
            UUID organizationId,
            UserStatus status,
            String search,
            int page,
            int size
    );

    List<UserResponse> getByOrganizationId(UUID organizationId);

    UserResponse update(UUID userId, UpdateUserRequest request);

    UserResponse updateStatus(UUID userId, UserStatus status);

    void delete(UUID userId);

    void changePassword(UUID userId, String currentPassword, String newPassword);

    void resetPasswordByAdmin(UUID adminUserId, UUID targetUserId, String newPassword);
}
