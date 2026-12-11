package com.shuklaji.apiaura.organization.service;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.common.enums.OrganizationStatus;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.common.response.PageResponse;
import com.shuklaji.apiaura.organization.dto.request.CreateOrganizationRequest;
import com.shuklaji.apiaura.organization.dto.request.UpdateOrganizationRequest;
import com.shuklaji.apiaura.organization.dto.response.OrganizationResponse;
import com.shuklaji.apiaura.organization.entity.Organization;
import com.shuklaji.apiaura.organization.entity.OrganizationMember;
import com.shuklaji.apiaura.organization.repository.OrganizationMemberRepository;
import com.shuklaji.apiaura.organization.repository.OrganizationRepository;
import com.shuklaji.apiaura.role.entity.MemberRole;
import com.shuklaji.apiaura.role.entity.Role;
import com.shuklaji.apiaura.role.repository.MemberRoleRepository;
import com.shuklaji.apiaura.role.repository.RoleRepository;
import com.shuklaji.apiaura.role.service.RbacAccessGuard;
import com.shuklaji.apiaura.user.entity.User;
import com.shuklaji.apiaura.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrganizationServiceImpl implements OrganizationService {

    private static final String ADMIN_ROLE_CODE = "ADMIN";
    private static final int MAX_PAGE_SIZE = 100;

    private final OrganizationRepository organizationRepository;
    private final OrganizationMemberRepository organizationMemberRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final MemberRoleRepository memberRoleRepository;
    private final RbacAccessGuard rbacAccessGuard;

    @Override
    @Transactional
    public OrganizationResponse create(UUID ownerId, CreateOrganizationRequest request) {
        String normalizedSlug = normalizeSlug(request.getSlug());
        if (organizationRepository.existsBySlugIgnoreCase(normalizedSlug)) {
            throw new BadRequestException("Organization slug already exists: " + normalizedSlug);
        }

        User owner = userRepository.findById(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Owner not found: " + ownerId));
        if (owner.getStatus() != UserStatus.ACTIVE) {
            throw new BadRequestException("Organization owner account must be ACTIVE");
        }

        Organization organization = new Organization();
        organization.setName(request.getName().trim());
        organization.setSlug(normalizedSlug);
        organization.setOwner(owner);
        organization.setStatus(OrganizationStatus.ACTIVE);
        applyMetadata(
                organization,
                request.getLegalName(),
                request.getDescription(),
                request.getEmail(),
                request.getPhone(),
                request.getWebsiteUrl(),
                request.getLogoUrl(),
                request.getIndustry(),
                request.getCompanySize(),
                request.getTaxId(),
                request.getRegistrationNumber(),
                request.getAddressLine1(),
                request.getAddressLine2(),
                request.getCity(),
                request.getState(),
                request.getPostalCode(),
                request.getCountry(),
                request.getTimezone()
        );

        organization = organizationRepository.save(organization);

        ensureOwnerMembershipAndAdminRole(organization, owner, true);

        return OrganizationResponse.from(organization);
    }

    @Override
    public OrganizationResponse getById(UUID organizationId) {
        Organization organization = findOrganization(organizationId);
        rbacAccessGuard.assertCanReadOrganization(organization.getId());
        return OrganizationResponse.from(organization);
    }

    @Override
    public OrganizationResponse getBySlug(String slug) {
        if (!StringUtils.hasText(slug)) {
            throw new BadRequestException("Slug must not be blank");
        }
        Organization organization = organizationRepository.findBySlugIgnoreCase(slug.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found: " + slug));
        rbacAccessGuard.assertCanReadOrganization(organization.getId());
        return OrganizationResponse.from(organization);
    }

    @Override
    public List<OrganizationResponse> getAccessible(boolean all, OrganizationStatus status, String search) {
        List<Organization> organizations;
        if (all && rbacAccessGuard.isSuperAdmin()) {
            organizations = organizationRepository.findAll();
        } else {
            UUID currentUserId = rbacAccessGuard.requireCurrentUserId();
            organizations = organizationRepository.findAllAccessibleByUserId(
                    currentUserId,
                    OrganizationMemberStatus.ACTIVE
            );
        }

        String lowerSearch = StringUtils.hasText(search) ? search.trim().toLowerCase(Locale.ROOT) : null;
        return organizations.stream()
                .filter(org -> status == null || org.getStatus() == status)
                .filter(org -> lowerSearch == null
                        || (org.getName() != null && org.getName().toLowerCase(Locale.ROOT).contains(lowerSearch))
                        || (org.getSlug() != null && org.getSlug().toLowerCase(Locale.ROOT).contains(lowerSearch)))
                .map(OrganizationResponse::from)
                .toList();
    }

    @Override
    public PageResponse<OrganizationResponse> searchPaged(
            boolean all,
            OrganizationStatus status,
            String search,
            int page,
            int size
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(safePage, safeSize);
        String normalizedSearch = trimToNull(search);

        Page<Organization> orgPage;
        if (all && rbacAccessGuard.isSuperAdmin()) {
            orgPage = organizationRepository.searchAll(normalizedSearch, status, pageable);
        } else {
            UUID currentUserId = rbacAccessGuard.requireCurrentUserId();
            orgPage = organizationRepository.searchAccessibleByUserId(
                    currentUserId,
                    OrganizationMemberStatus.ACTIVE,
                    normalizedSearch,
                    status,
                    pageable
            );
        }

        return PageResponse.<OrganizationResponse>builder()
                .content(orgPage.getContent().stream().map(OrganizationResponse::from).toList())
                .page(orgPage.getNumber())
                .size(orgPage.getSize())
                .totalElements(orgPage.getTotalElements())
                .totalPages(orgPage.getTotalPages())
                .first(orgPage.isFirst())
                .last(orgPage.isLast())
                .build();
    }

    @Override
    public List<OrganizationResponse> getAll() {
        return organizationRepository.findAll().stream()
                .map(OrganizationResponse::from)
                .toList();
    }

    @Override
    public List<OrganizationResponse> getByOwner(UUID ownerId) {
        return organizationRepository.findByOwnerId(ownerId).stream()
                .map(OrganizationResponse::from)
                .toList();
    }

    @Override
    @Transactional
    public OrganizationResponse update(UUID organizationId, UpdateOrganizationRequest request) {
        Organization organization = findOrganization(organizationId);
        rbacAccessGuard.assertCanManageOrganization(organizationId);

        if (StringUtils.hasText(request.getSlug())) {
            String normalizedSlug = normalizeSlug(request.getSlug());
            if (!normalizedSlug.equalsIgnoreCase(organization.getSlug())
                    && organizationRepository.existsBySlugIgnoreCase(normalizedSlug)) {
                throw new BadRequestException("Organization slug already exists: " + normalizedSlug);
            }
            organization.setSlug(normalizedSlug);
        }

        if (StringUtils.hasText(request.getName())) {
            organization.setName(request.getName().trim());
        }
        if (request.getStatus() != null) {
            organization.setStatus(request.getStatus());
        }

        applyMetadata(
                organization,
                request.getLegalName(),
                request.getDescription(),
                request.getEmail(),
                request.getPhone(),
                request.getWebsiteUrl(),
                request.getLogoUrl(),
                request.getIndustry(),
                request.getCompanySize(),
                request.getTaxId(),
                request.getRegistrationNumber(),
                request.getAddressLine1(),
                request.getAddressLine2(),
                request.getCity(),
                request.getState(),
                request.getPostalCode(),
                request.getCountry(),
                request.getTimezone()
        );

        if (request.getOwnerId() != null
                && (organization.getOwner() == null || !organization.getOwner().getId().equals(request.getOwnerId()))) {
            assertOwnerOrSuperAdmin(organization);
            User newOwner = userRepository.findById(request.getOwnerId())
                    .orElseThrow(() -> new ResourceNotFoundException("New owner not found: " + request.getOwnerId()));
            if (newOwner.getStatus() != UserStatus.ACTIVE) {
                throw new BadRequestException("New organization owner must have ACTIVE status");
            }
            organization.setOwner(newOwner);
            ensureOwnerMembershipAndAdminRole(organization, newOwner, false);
        }

        return OrganizationResponse.from(organizationRepository.save(organization));
    }

    @Override
    @Transactional
    public OrganizationResponse updateStatus(UUID organizationId, OrganizationStatus status) {
        if (status == null) {
            throw new BadRequestException("Organization status must not be null");
        }
        Organization organization = findOrganization(organizationId);
        assertOwnerOrSuperAdmin(organization);
        organization.setStatus(status);
        return OrganizationResponse.from(organizationRepository.save(organization));
    }

    @Override
    @Transactional
    public void delete(UUID organizationId) {
        Organization organization = findOrganization(organizationId);
        assertOwnerOrSuperAdmin(organization);
        organizationRepository.delete(organization);
    }

    private void ensureOwnerMembershipAndAdminRole(
            Organization organization,
            User owner,
            boolean setAsDefault
    ) {
        List<OrganizationMember> existingOwnerMemberships = organizationMemberRepository.findByUserId(owner.getId());
        if (setAsDefault) {
            for (OrganizationMember existing : existingOwnerMemberships) {
                if (existing.isDefaultOrganization()) {
                    existing.setDefaultOrganization(false);
                }
            }
            if (!existingOwnerMemberships.isEmpty()) {
                organizationMemberRepository.saveAll(existingOwnerMemberships);
            }
        }

        OrganizationMember member = organizationMemberRepository
                .findByOrganizationIdAndUserId(organization.getId(), owner.getId())
                .map(existing -> {
                    existing.setStatus(OrganizationMemberStatus.ACTIVE);
                    if (setAsDefault || existingOwnerMemberships.isEmpty()) {
                        existing.setDefaultOrganization(true);
                    }
                    if (existing.getJoinedAt() == null) {
                        existing.setJoinedAt(Instant.now());
                    }
                    return organizationMemberRepository.save(existing);
                })
                .orElseGet(() -> {
                    OrganizationMember created = new OrganizationMember();
                    created.setOrganization(organization);
                    created.setUser(owner);
                    created.setStatus(OrganizationMemberStatus.ACTIVE);
                    created.setDefaultOrganization(setAsDefault || existingOwnerMemberships.isEmpty());
                    created.setInvitedBy(owner);
                    created.setJoinedAt(Instant.now());
                    return organizationMemberRepository.save(created);
                });

        roleRepository.findByCodeAndOrganizationIsNull(ADMIN_ROLE_CODE).ifPresent(adminRole -> {
            if (!memberRoleRepository.existsByMemberIdAndRoleId(member.getId(), adminRole.getId())) {
                MemberRole memberRole = new MemberRole();
                memberRole.setMember(member);
                memberRole.setRole(adminRole);
                memberRole.setAssignedBy(owner);
                memberRoleRepository.save(memberRole);
            }
        });
    }

    private void assertOwnerOrSuperAdmin(Organization organization) {
        if (rbacAccessGuard.isSuperAdmin()) {
            return;
        }
        UUID currentUserId = rbacAccessGuard.requireCurrentUserId();
        if (organization.getOwner() == null || !organization.getOwner().getId().equals(currentUserId)) {
            throw new AccessDeniedException(
                    "Only the organization owner or a Super Administrator can perform this action"
            );
        }
    }

    private void applyMetadata(
            Organization org,
            String legalName,
            String description,
            String email,
            String phone,
            String websiteUrl,
            String logoUrl,
            String industry,
            String companySize,
            String taxId,
            String registrationNumber,
            String addressLine1,
            String addressLine2,
            String city,
            String state,
            String postalCode,
            String country,
            String timezone
    ) {
        if (legalName != null) org.setLegalName(trimToNull(legalName));
        if (description != null) org.setDescription(trimToNull(description));
        if (email != null) org.setEmail(trimToNull(email));
        if (phone != null) org.setPhone(trimToNull(phone));
        if (websiteUrl != null) org.setWebsiteUrl(trimToNull(websiteUrl));
        if (logoUrl != null) org.setLogoUrl(trimToNull(logoUrl));
        if (industry != null) org.setIndustry(trimToNull(industry));
        if (companySize != null) org.setCompanySize(trimToNull(companySize));
        if (taxId != null) org.setTaxId(trimToNull(taxId));
        if (registrationNumber != null) org.setRegistrationNumber(trimToNull(registrationNumber));
        if (addressLine1 != null) org.setAddressLine1(trimToNull(addressLine1));
        if (addressLine2 != null) org.setAddressLine2(trimToNull(addressLine2));
        if (city != null) org.setCity(trimToNull(city));
        if (state != null) org.setState(trimToNull(state));
        if (postalCode != null) org.setPostalCode(trimToNull(postalCode));
        if (country != null) org.setCountry(trimToNull(country));
        if (timezone != null) org.setTimezone(trimToNull(timezone));
    }

    private Organization findOrganization(UUID organizationId) {
        return organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found: " + organizationId));
    }

    private String normalizeSlug(String slug) {
        return slug.trim().toLowerCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
