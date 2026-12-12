import { Component, computed, effect, inject, input, output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  AdminOrganization,
  AdminUser,
  CreateOrganizationPayload,
  OrganizationStatus,
  UpdateOrganizationPayload,
} from '../../../../core/models/admin.models';
import { getSafeHttpUrl, slugifyOrganizationName } from '../../shared/admin-resource-helper';

export type OrganizationFormPayload = CreateOrganizationPayload & {
  status?: OrganizationStatus;
  ownerId?: string;
};

@Component({
  selector: 'app-org-form-dialog',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './org-form-dialog.component.html',
})
export class OrgFormDialogComponent {
  private readonly fb = inject(FormBuilder);

  readonly isOpen = input<boolean>(false);
  readonly isEdit = input<boolean>(false);
  readonly org = input<AdminOrganization | null>(null);
  readonly availableOwners = input<AdminUser[]>([]);
  readonly canTransferOwnership = input<boolean>(false);
  readonly isLoading = input<boolean>(false);

  readonly submitted = output<OrganizationFormPayload>();
  readonly cancelled = output<void>();

  readonly statusOptions: OrganizationStatus[] = ['ACTIVE', 'INACTIVE', 'SUSPENDED', 'ARCHIVED'];

  private slugManuallyEdited = false;

  readonly form: FormGroup = this.fb.group({
    name: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(150)]],
    slug: [
      '',
      [
        Validators.required,
        Validators.minLength(2),
        Validators.maxLength(150),
        Validators.pattern(/^[a-zA-Z0-9-]+$/),
      ],
    ],
    legalName: ['', [Validators.maxLength(200)]],
    description: ['', [Validators.maxLength(1000)]],
    email: ['', [Validators.email, Validators.maxLength(255)]],
    phone: ['', [Validators.maxLength(30)]],
    websiteUrl: ['', [Validators.maxLength(255)]],
    logoUrl: ['', [Validators.maxLength(500)]],
    industry: ['', [Validators.maxLength(100)]],
    companySize: ['', [Validators.maxLength(30)]],
    taxId: ['', [Validators.maxLength(100)]],
    registrationNumber: ['', [Validators.maxLength(100)]],
    addressLine1: ['', [Validators.maxLength(255)]],
    addressLine2: ['', [Validators.maxLength(255)]],
    city: ['', [Validators.maxLength(100)]],
    state: ['', [Validators.maxLength(100)]],
    postalCode: ['', [Validators.maxLength(20)]],
    country: ['', [Validators.maxLength(100)]],
    timezone: ['', [Validators.maxLength(64)]],
    status: ['ACTIVE' as OrganizationStatus],
    ownerId: [''],
  });

  readonly activeOwnerCandidates = computed(() =>
    this.availableOwners().filter((u) => u.status === 'ACTIVE'),
  );

  constructor() {
    effect(() => {
      const open = this.isOpen();
      const edit = this.isEdit();
      const o = this.org();
      const canTransfer = this.canTransferOwnership();

      if (!open) {
        return;
      }

      const ownerControl = this.form.get('ownerId');
      if (ownerControl) {
        if (edit && canTransfer) {
          ownerControl.enable({ emitEvent: false });
        } else {
          ownerControl.disable({ emitEvent: false });
        }
      }

      if (edit && o) {
        this.slugManuallyEdited = true;
        this.form.patchValue({
          name: o.name || '',
          slug: o.slug || '',
          legalName: o.legalName || '',
          description: o.description || '',
          email: o.email || '',
          phone: o.phone || '',
          websiteUrl: o.websiteUrl || '',
          logoUrl: o.logoUrl || '',
          industry: o.industry || '',
          companySize: o.companySize || '',
          taxId: o.taxId || '',
          registrationNumber: o.registrationNumber || '',
          addressLine1: o.addressLine1 || '',
          addressLine2: o.addressLine2 || '',
          city: o.city || '',
          state: o.state || '',
          postalCode: o.postalCode || '',
          country: o.country || '',
          timezone: o.timezone || '',
          status: o.status || 'ACTIVE',
          ownerId: o.ownerId || '',
        });
      } else {
        this.slugManuallyEdited = false;
        this.form.reset({
          name: '',
          slug: '',
          legalName: '',
          description: '',
          email: '',
          phone: '',
          websiteUrl: '',
          logoUrl: '',
          industry: '',
          companySize: '',
          taxId: '',
          registrationNumber: '',
          addressLine1: '',
          addressLine2: '',
          city: '',
          state: '',
          postalCode: '',
          country: '',
          timezone: '',
          status: 'ACTIVE',
          ownerId: '',
        });
      }
    });
  }

  safeLogoPreview(): string | null {
    return getSafeHttpUrl(this.form.get('logoUrl')?.value);
  }

  onNameInput(event: Event): void {
    if (this.isEdit() || this.slugManuallyEdited) {
      return;
    }
    const val = (event.target as HTMLInputElement).value;
    this.form.get('slug')?.setValue(slugifyOrganizationName(val), { emitEvent: false });
  }

  onSlugInput(): void {
    this.slugManuallyEdited = true;
  }

  onSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const val = this.form.getRawValue();
    const baseName = (val.name || '').trim();
    const baseSlug = (val.slug || '').trim().toLowerCase();

    if (this.isEdit()) {
      const currentOrg = this.org();
      const payload: OrganizationFormPayload = {
        name: baseName,
        slug: baseSlug,
        legalName: trimToString(val.legalName),
        description: trimToString(val.description),
        email: trimToString(val.email),
        phone: trimToString(val.phone),
        websiteUrl: trimToString(val.websiteUrl),
        logoUrl: trimToString(val.logoUrl),
        industry: trimToString(val.industry),
        companySize: trimToString(val.companySize),
        taxId: trimToString(val.taxId),
        registrationNumber: trimToString(val.registrationNumber),
        addressLine1: trimToString(val.addressLine1),
        addressLine2: trimToString(val.addressLine2),
        city: trimToString(val.city),
        state: trimToString(val.state),
        postalCode: trimToString(val.postalCode),
        country: trimToString(val.country),
        timezone: trimToString(val.timezone),
        status: val.status || 'ACTIVE',
      };

      if (this.canTransferOwnership() && val.ownerId && val.ownerId !== currentOrg?.ownerId) {
        payload.ownerId = val.ownerId;
      }

      this.submitted.emit(payload);
      return;
    }

    const createPayload: CreateOrganizationPayload = {
      name: baseName,
      slug: baseSlug,
    };
    assignIfPresent(createPayload, 'legalName', val.legalName);
    assignIfPresent(createPayload, 'description', val.description);
    assignIfPresent(createPayload, 'email', val.email);
    assignIfPresent(createPayload, 'phone', val.phone);
    assignIfPresent(createPayload, 'websiteUrl', val.websiteUrl);
    assignIfPresent(createPayload, 'logoUrl', val.logoUrl);
    assignIfPresent(createPayload, 'industry', val.industry);
    assignIfPresent(createPayload, 'companySize', val.companySize);
    assignIfPresent(createPayload, 'taxId', val.taxId);
    assignIfPresent(createPayload, 'registrationNumber', val.registrationNumber);
    assignIfPresent(createPayload, 'addressLine1', val.addressLine1);
    assignIfPresent(createPayload, 'addressLine2', val.addressLine2);
    assignIfPresent(createPayload, 'city', val.city);
    assignIfPresent(createPayload, 'state', val.state);
    assignIfPresent(createPayload, 'postalCode', val.postalCode);
    assignIfPresent(createPayload, 'country', val.country);
    assignIfPresent(createPayload, 'timezone', val.timezone);

    this.submitted.emit(createPayload);
  }
}

function trimToString(value: string | null | undefined): string {
  return (value || '').trim();
}

function assignIfPresent(
  target: CreateOrganizationPayload,
  key: keyof CreateOrganizationPayload,
  value: string | null | undefined,
): void {
  const trimmed = (value || '').trim();
  if (trimmed) {
    (target as unknown as Record<string, string>)[key] = trimmed;
  }
}
