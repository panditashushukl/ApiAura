import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, map, tap } from 'rxjs';
import { environment } from '../../../environments/environment.development';
import { ApiCacheService, CACHE_POLICIES } from '../data/api-cache.service';
import { ApiResponse } from '../models/auth.models';
import {
  AddOrganizationMemberPayload,
  AdminOrganization,
  AdminPermission,
  AdminRole,
  AdminUser,
  CreateOrganizationPayload,
  CreatePermissionPayload,
  CreateRolePayload,
  CreateUserPayload,
  OrganizationMember,
  OrganizationMemberStatus,
  OrganizationStatus,
  PageResponse,
  UpdateOrganizationMemberPayload,
  UpdateOrganizationPayload,
  UpdateRolePayload,
  UpdateUserPayload,
} from '../models/admin.models';

@Injectable({
  providedIn: 'root',
})
export class AdminService {
  private readonly http = inject(HttpClient);
  private readonly apiCache = inject(ApiCacheService);
  private readonly baseUrl = environment.apiBaseUrl;

  // --- Users CRUD ---

  getUsers(forceRefresh = false): Observable<AdminUser[]> {
    return this.apiCache.fetch(
      'admin:users',
      () =>
        this.http
          .get<ApiResponse<AdminUser[]>>(`${this.baseUrl}/users`, { withCredentials: true })
          .pipe(map((res) => res.data || [])),
      CACHE_POLICIES.OPERATIONAL,
      { forceRefresh },
    );
  }

  getUsersPaged(query?: {
    organizationId?: string;
    status?: string;
    search?: string;
    page?: number;
    size?: number;
  }): Observable<PageResponse<AdminUser>> {
    const params: Record<string, string> = {};
    if (query?.organizationId) params['organizationId'] = query.organizationId;
    if (query?.status) params['status'] = query.status;
    if (query?.search) params['search'] = query.search;
    if (query?.page !== undefined) params['page'] = String(query.page);
    if (query?.size !== undefined) params['size'] = String(query.size);

    return this.http
      .get<ApiResponse<PageResponse<AdminUser>>>(`${this.baseUrl}/users/paged`, {
        params,
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  getUserById(userId: string): Observable<AdminUser> {
    return this.http
      .get<ApiResponse<AdminUser>>(`${this.baseUrl}/users/${userId}`, { withCredentials: true })
      .pipe(map((res) => res.data));
  }

  createUser(payload: CreateUserPayload): Observable<AdminUser> {
    return this.http
      .post<ApiResponse<AdminUser>>(`${this.baseUrl}/users`, payload, { withCredentials: true })
      .pipe(
        map((res) => res.data),
        tap(() => this.apiCache.invalidateByPrefix('admin:users')),
      );
  }

  updateUser(userId: string, payload: UpdateUserPayload): Observable<AdminUser> {
    return this.http
      .patch<ApiResponse<AdminUser>>(`${this.baseUrl}/users/${userId}`, payload, {
        withCredentials: true,
      })
      .pipe(
        map((res) => res.data),
        tap(() => this.apiCache.invalidateByPrefix('admin:users')),
      );
  }

  updateUserStatus(userId: string, status: string): Observable<AdminUser> {
    return this.http
      .patch<ApiResponse<AdminUser>>(
        `${this.baseUrl}/users/${userId}/status`,
        {},
        {
          params: { status },
          withCredentials: true,
        },
      )
      .pipe(
        map((res) => res.data),
        tap(() => this.apiCache.invalidateByPrefix('admin:users')),
      );
  }

  deleteUser(userId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/users/${userId}`, { withCredentials: true })
      .pipe(
        map(() => void 0),
        tap(() => this.apiCache.invalidateByPrefix('admin:users')),
      );
  }

  getUserRoles(userId: string): Observable<AdminRole[]> {
    return this.http
      .get<ApiResponse<AdminRole[]>>(`${this.baseUrl}/users/${userId}/roles`, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data || []));
  }

  assignRoleToUser(userId: string, roleId: string): Observable<void> {
    return this.http
      .put<ApiResponse<void>>(
        `${this.baseUrl}/users/${userId}/roles/${roleId}`,
        {},
        { withCredentials: true },
      )
      .pipe(map(() => void 0));
  }

  removeRoleFromUser(userId: string, roleId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/users/${userId}/roles/${roleId}`, {
        withCredentials: true,
      })
      .pipe(map(() => void 0));
  }

  setUserRoles(userId: string, roleIds: string[]): Observable<void> {
    return this.http
      .put<ApiResponse<void>>(`${this.baseUrl}/users/${userId}/roles`, roleIds, {
        withCredentials: true,
      })
      .pipe(map(() => void 0));
  }

  resetUserPassword(userId: string, newPassword: string): Observable<void> {
    return this.http
      .post<ApiResponse<void>>(
        `${this.baseUrl}/users/${userId}/reset-password`,
        { newPassword },
        { withCredentials: true },
      )
      .pipe(map(() => void 0));
  }

  // --- Roles CRUD ---

  getRoles(forceRefresh = false): Observable<AdminRole[]> {
    return this.apiCache.fetch(
      'admin:roles',
      () =>
        this.http
          .get<ApiResponse<AdminRole[]>>(`${this.baseUrl}/roles`, { withCredentials: true })
          .pipe(map((res) => res.data || [])),
      CACHE_POLICIES.LIST,
      { forceRefresh },
    );
  }

  getRoleById(roleId: string): Observable<AdminRole> {
    return this.http
      .get<ApiResponse<AdminRole>>(`${this.baseUrl}/roles/${roleId}`, { withCredentials: true })
      .pipe(map((res) => res.data));
  }

  createRole(payload: CreateRolePayload): Observable<AdminRole> {
    return this.http
      .post<ApiResponse<AdminRole>>(`${this.baseUrl}/roles`, payload, { withCredentials: true })
      .pipe(
        map((res) => res.data),
        tap(() => this.apiCache.invalidateByPrefix('admin:roles')),
      );
  }

  updateRole(roleId: string, payload: UpdateRolePayload): Observable<AdminRole> {
    return this.http
      .patch<ApiResponse<AdminRole>>(`${this.baseUrl}/roles/${roleId}`, payload, {
        withCredentials: true,
      })
      .pipe(
        map((res) => res.data),
        tap(() => this.apiCache.invalidateByPrefix('admin:roles')),
      );
  }

  deleteRole(roleId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/roles/${roleId}`, { withCredentials: true })
      .pipe(
        map(() => void 0),
        tap(() => this.apiCache.invalidateByPrefix('admin:roles')),
      );
  }

  getRolePermissions(roleId: string): Observable<AdminPermission[]> {
    return this.http
      .get<ApiResponse<AdminPermission[]>>(`${this.baseUrl}/roles/${roleId}/permissions`, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data || []));
  }

  grantPermissionToRole(roleId: string, permissionId: string): Observable<void> {
    return this.http
      .put<ApiResponse<void>>(
        `${this.baseUrl}/roles/${roleId}/permissions/${permissionId}`,
        {},
        { withCredentials: true },
      )
      .pipe(map(() => void 0));
  }

  revokePermissionFromRole(roleId: string, permissionId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/roles/${roleId}/permissions/${permissionId}`, {
        withCredentials: true,
      })
      .pipe(map(() => void 0));
  }

  // --- Permissions CRUD ---

  getPermissions(forceRefresh = false): Observable<AdminPermission[]> {
    return this.apiCache.fetch(
      'admin:permissions',
      () =>
        this.http
          .get<ApiResponse<AdminPermission[]>>(`${this.baseUrl}/permissions`, {
            withCredentials: true,
          })
          .pipe(map((res) => res.data || [])),
      CACHE_POLICIES.CATALOG,
      { forceRefresh },
    );
  }

  createPermission(payload: CreatePermissionPayload): Observable<AdminPermission> {
    return this.http
      .post<ApiResponse<AdminPermission>>(`${this.baseUrl}/permissions`, payload, {
        withCredentials: true,
      })
      .pipe(
        map((res) => res.data),
        tap(() => this.apiCache.invalidateByPrefix('admin:permissions')),
      );
  }

  deletePermission(permissionId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/permissions/${permissionId}`, {
        withCredentials: true,
      })
      .pipe(
        map(() => void 0),
        tap(() => this.apiCache.invalidateByPrefix('admin:permissions')),
      );
  }

  // --- Organizations CRUD ---

  getOrganizations(
    query?: {
      all?: boolean;
      status?: OrganizationStatus;
      search?: string;
    },
    forceRefresh = false,
  ): Observable<AdminOrganization[]> {
    const params: Record<string, string> = {};
    if (query?.all !== undefined) {
      params['all'] = String(query.all);
    }
    if (query?.status) {
      params['status'] = query.status;
    }
    if (query?.search) {
      params['search'] = query.search;
    }
    const cacheKey = `admin:orgs:${query?.all ?? ''}:${query?.status ?? ''}:${query?.search ?? ''}`;
    return this.apiCache.fetch(
      cacheKey,
      () =>
        this.http
          .get<ApiResponse<AdminOrganization[]>>(`${this.baseUrl}/organizations`, {
            params,
            withCredentials: true,
          })
          .pipe(map((res) => res.data || [])),
      CACHE_POLICIES.LIST,
      { forceRefresh },
    );
  }

  getAllOrganizations(): Observable<AdminOrganization[]> {
    return this.http
      .get<ApiResponse<AdminOrganization[]>>(`${this.baseUrl}/organizations/all`, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data || []));
  }

  getOrganizationsPaged(query?: {
    all?: boolean;
    status?: OrganizationStatus;
    search?: string;
    page?: number;
    size?: number;
  }): Observable<PageResponse<AdminOrganization>> {
    const params: Record<string, string> = {};
    if (query?.all !== undefined) params['all'] = String(query.all);
    if (query?.status) params['status'] = query.status;
    if (query?.search) params['search'] = query.search;
    if (query?.page !== undefined) params['page'] = String(query.page);
    if (query?.size !== undefined) params['size'] = String(query.size);

    return this.http
      .get<ApiResponse<PageResponse<AdminOrganization>>>(`${this.baseUrl}/organizations/paged`, {
        params,
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  getOrganizationById(orgId: string): Observable<AdminOrganization> {
    return this.http
      .get<ApiResponse<AdminOrganization>>(`${this.baseUrl}/organizations/${orgId}`, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  getOrganizationBySlug(slug: string): Observable<AdminOrganization> {
    return this.http
      .get<ApiResponse<AdminOrganization>>(`${this.baseUrl}/organizations/slug/${slug}`, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  getOrganizationUsers(orgId: string): Observable<AdminUser[]> {
    return this.http
      .get<ApiResponse<AdminUser[]>>(`${this.baseUrl}/organizations/${orgId}/users`, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data || []));
  }

  createOrganization(payload: CreateOrganizationPayload): Observable<AdminOrganization> {
    return this.http
      .post<ApiResponse<AdminOrganization>>(`${this.baseUrl}/organizations`, payload, {
        withCredentials: true,
      })
      .pipe(
        map((res) => res.data),
        tap(() => this.apiCache.invalidateByPrefix('admin:orgs')),
      );
  }

  updateOrganization(
    orgId: string,
    payload: UpdateOrganizationPayload,
  ): Observable<AdminOrganization> {
    return this.http
      .patch<ApiResponse<AdminOrganization>>(`${this.baseUrl}/organizations/${orgId}`, payload, {
        withCredentials: true,
      })
      .pipe(
        map((res) => res.data),
        tap(() => this.apiCache.invalidateByPrefix('admin:orgs')),
      );
  }

  updateOrganizationStatus(
    orgId: string,
    status: OrganizationStatus,
  ): Observable<AdminOrganization> {
    return this.http
      .patch<ApiResponse<AdminOrganization>>(
        `${this.baseUrl}/organizations/${orgId}/status`,
        {},
        {
          params: { status },
          withCredentials: true,
        },
      )
      .pipe(
        map((res) => res.data),
        tap(() => this.apiCache.invalidateByPrefix('admin:orgs')),
      );
  }

  deleteOrganization(orgId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/organizations/${orgId}`, {
        withCredentials: true,
      })
      .pipe(
        map(() => void 0),
        tap(() => this.apiCache.invalidateByPrefix('admin:orgs')),
      );
  }

  // --- Organization Members CRUD ---

  getOrganizationMembers(
    orgId: string,
    query?: { status?: OrganizationMemberStatus; search?: string },
  ): Observable<OrganizationMember[]> {
    const params: Record<string, string> = {};
    if (query?.status) params['status'] = query.status;
    if (query?.search) params['search'] = query.search;
    return this.http
      .get<ApiResponse<OrganizationMember[]>>(`${this.baseUrl}/organizations/${orgId}/members`, {
        params,
        withCredentials: true,
      })
      .pipe(map((res) => res.data || []));
  }

  getOrganizationMember(orgId: string, userId: string): Observable<OrganizationMember> {
    return this.http
      .get<ApiResponse<OrganizationMember>>(
        `${this.baseUrl}/organizations/${orgId}/members/${userId}`,
        { withCredentials: true },
      )
      .pipe(map((res) => res.data));
  }

  addOrganizationMember(
    orgId: string,
    payload: AddOrganizationMemberPayload,
  ): Observable<OrganizationMember> {
    return this.http
      .post<ApiResponse<OrganizationMember>>(
        `${this.baseUrl}/organizations/${orgId}/members`,
        payload,
        { withCredentials: true },
      )
      .pipe(map((res) => res.data));
  }

  updateOrganizationMember(
    orgId: string,
    userId: string,
    payload: UpdateOrganizationMemberPayload,
  ): Observable<OrganizationMember> {
    return this.http
      .patch<ApiResponse<OrganizationMember>>(
        `${this.baseUrl}/organizations/${orgId}/members/${userId}`,
        payload,
        { withCredentials: true },
      )
      .pipe(map((res) => res.data));
  }

  removeOrganizationMember(orgId: string, userId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/organizations/${orgId}/members/${userId}`, {
        withCredentials: true,
      })
      .pipe(map(() => void 0));
  }

  getOrganizationMemberRoles(orgId: string, userId: string): Observable<AdminRole[]> {
    return this.http
      .get<ApiResponse<AdminRole[]>>(
        `${this.baseUrl}/organizations/${orgId}/members/${userId}/roles`,
        { withCredentials: true },
      )
      .pipe(map((res) => res.data || []));
  }

  setOrganizationMemberRoles(
    orgId: string,
    userId: string,
    roleIds: string[],
  ): Observable<AdminRole[]> {
    return this.http
      .put<ApiResponse<AdminRole[]>>(
        `${this.baseUrl}/organizations/${orgId}/members/${userId}/roles`,
        roleIds,
        { withCredentials: true },
      )
      .pipe(map((res) => res.data || []));
  }
}

