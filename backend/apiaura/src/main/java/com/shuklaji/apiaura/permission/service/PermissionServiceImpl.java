package com.shuklaji.apiaura.permission.service;

import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.permission.dto.request.CreatePermissionRequest;
import com.shuklaji.apiaura.permission.dto.request.UpdatePermissionRequest;
import com.shuklaji.apiaura.permission.dto.response.PermissionResponse;
import com.shuklaji.apiaura.permission.entity.Permission;
import com.shuklaji.apiaura.permission.repository.PermissionRepository;
import com.shuklaji.apiaura.permission.repository.RolePermissionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PermissionServiceImpl implements PermissionService {

    private final PermissionRepository permissionRepository;
    private final RolePermissionRepository rolePermissionRepository;

    @Override
    @Transactional
    public PermissionResponse create(CreatePermissionRequest request) {
        String normalizedCode = normalizeCode(request.getCode());
        if (permissionRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new BadRequestException("Permission code already exists: " + normalizedCode);
        }

        Permission permission = new Permission();
        permission.setName(request.getName().trim());
        permission.setCode(normalizedCode);
        permission.setResource(request.getResource().trim().toLowerCase(Locale.ROOT));
        permission.setAction(request.getAction().trim().toLowerCase(Locale.ROOT));
        permission.setDescription(trimToNull(request.getDescription()));

        if (PermissionResponse.isWildcard(permission)) {
            throw new BadRequestException("Wildcard permissions are reserved and cannot be created");
        }

        return PermissionResponse.from(permissionRepository.save(permission));
    }

    @Override
    public PermissionResponse getById(UUID permissionId) {
        Permission permission = findNonWildcardPermission(permissionId);
        return PermissionResponse.from(permission);
    }

    @Override
    public List<PermissionResponse> getAll(String resource, String search) {
        List<Permission> permissions = StringUtils.hasText(resource)
                ? permissionRepository.findByResourceIgnoreCaseOrderByActionAsc(resource.trim())
                : permissionRepository.findAllByOrderByResourceAscActionAsc();

        String normalizedSearch = StringUtils.hasText(search)
                ? search.trim().toLowerCase(Locale.ROOT)
                : null;

        return permissions.stream()
                .filter(p -> !PermissionResponse.isWildcard(p))
                .filter(p -> matchesSearch(p, normalizedSearch))
                .map(PermissionResponse::from)
                .toList();
    }

    @Override
    public List<PermissionResponse> getByResource(String resource) {
        if (!StringUtils.hasText(resource)) {
            throw new BadRequestException("Resource filter must not be blank");
        }
        return permissionRepository.findByResourceIgnoreCaseOrderByActionAsc(resource.trim())
                .stream()
                .filter(p -> !PermissionResponse.isWildcard(p))
                .map(PermissionResponse::from)
                .toList();
    }

    @Override
    @Transactional
    public PermissionResponse update(UUID permissionId, UpdatePermissionRequest request) {
        Permission permission = findNonWildcardPermission(permissionId);

        if (StringUtils.hasText(request.getName())) {
            permission.setName(request.getName().trim());
        }
        if (request.getDescription() != null) {
            permission.setDescription(trimToNull(request.getDescription()));
        }

        return PermissionResponse.from(permissionRepository.save(permission));
    }

    @Override
    @Transactional
    public void delete(UUID permissionId) {
        Permission permission = findNonWildcardPermission(permissionId);
        if (rolePermissionRepository.existsByPermissionId(permission.getId())) {
            throw new BadRequestException(
                    "Permission cannot be deleted while it is assigned to one or more roles"
            );
        }
        permissionRepository.delete(permission);
    }

    private Permission findNonWildcardPermission(UUID permissionId) {
        Permission permission = permissionRepository.findById(permissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Permission not found: " + permissionId));
        if (PermissionResponse.isWildcard(permission)) {
            throw new ResourceNotFoundException("Permission not found: " + permissionId);
        }
        return permission;
    }

    private boolean matchesSearch(Permission permission, String normalizedSearch) {
        if (normalizedSearch == null) {
            return true;
        }
        return containsIgnoreCase(permission.getName(), normalizedSearch)
                || containsIgnoreCase(permission.getCode(), normalizedSearch)
                || containsIgnoreCase(permission.getResource(), normalizedSearch)
                || containsIgnoreCase(permission.getAction(), normalizedSearch);
    }

    private boolean containsIgnoreCase(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    private String normalizeCode(String code) {
        return code.trim().toLowerCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }
}
