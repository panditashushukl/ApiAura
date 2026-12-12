export type UserStatus = 'ACTIVE' | 'INACTIVE' | 'SUSPENDED' | 'PENDING';

export interface AdminUserOrganization {
  id: string;
  name: string;
  slug: string;
}

export interface AdminUser {
  id: string;
  name: string;
  email: string;
  mobileNumber?: string;
  organizationId?: string;
  organizationName?: string;
  organizationSlug?: string;
  organizations?: AdminUserOrganization[];
  status: UserStatus;
  roles?: string[];
  permissions?: string[];
  createdAt?: string;
  updatedAt?: string;
  lastLoginAt?: string;
}

export interface CreateUserPayload {
  name: string;
  email: string;
  password: string;
  mobileNumber?: string;
  organizationId?: string;
  organizationIds?: string[];
  roleId?: string;
  roleIds?: string[];
}

export interface UpdateUserPayload {
  name?: string;
  email?: string;
  mobileNumber?: string;
  organizationId?: string;
  organizationIds?: string[];
  clearOrganization?: boolean;
  roleIds?: string[];
}

export interface AdminRole {
  id: string;
  name: string;
  code: string;
  description?: string;
  systemRole: boolean;
  organizationId?: string;
  organizationName?: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface CreateRolePayload {
  name: string;
  code: string;
  description?: string;
  systemRole?: boolean;
  organizationId?: string;
}

export interface UpdateRolePayload {
  name?: string;
  description?: string;
}

export interface AdminPermission {
  id: string;
  name: string;
  code: string;
  resource: string;
  action: string;
  description?: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface CreatePermissionPayload {
  name: string;
  code: string;
  resource: string;
  action: string;
  description?: string;
}

export type OrganizationStatus = 'ACTIVE' | 'INACTIVE' | 'SUSPENDED' | 'ARCHIVED';
export type OrganizationMemberStatus = 'ACTIVE' | 'INACTIVE' | 'SUSPENDED' | 'PENDING';

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

export interface AdminOrganization {
  id: string;
  name: string;
  legalName?: string;
  slug: string;
  description?: string;
  email?: string;
  phone?: string;
  websiteUrl?: string;
  logoUrl?: string;
  industry?: string;
  companySize?: string;
  taxId?: string;
  registrationNumber?: string;
  addressLine1?: string;
  addressLine2?: string;
  city?: string;
  state?: string;
  postalCode?: string;
  country?: string;
  timezone?: string;
  ownerId?: string;
  status?: OrganizationStatus;
  createdAt?: string;
  updatedAt?: string;
}

export interface OrganizationMetadataFields {
  legalName?: string;
  description?: string;
  email?: string;
  phone?: string;
  websiteUrl?: string;
  logoUrl?: string;
  industry?: string;
  companySize?: string;
  taxId?: string;
  registrationNumber?: string;
  addressLine1?: string;
  addressLine2?: string;
  city?: string;
  state?: string;
  postalCode?: string;
  country?: string;
  timezone?: string;
}

export interface CreateOrganizationPayload extends OrganizationMetadataFields {
  name: string;
  slug: string;
}

export interface UpdateOrganizationPayload extends OrganizationMetadataFields {
  name?: string;
  slug?: string;
  status?: OrganizationStatus;
  ownerId?: string;
}

export interface OrganizationMember {
  id: string;
  organizationId: string;
  organizationName?: string;
  userId: string;
  userName: string;
  userEmail: string;
  status: OrganizationMemberStatus;
  defaultOrganization: boolean;
  invitedByUserId?: string;
  joinedAt?: string;
  createdAt?: string;
  updatedAt?: string;
  roles?: string[];
}

export interface AddOrganizationMemberPayload {
  userId: string;
  status?: OrganizationMemberStatus;
  defaultOrganization?: boolean;
  roleIds?: string[];
}

export interface UpdateOrganizationMemberPayload {
  status?: OrganizationMemberStatus;
  defaultOrganization?: boolean;
}


