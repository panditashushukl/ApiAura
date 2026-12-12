import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AdminService } from './admin.service';

describe('AdminService (Organisation & Member CRUD)', () => {
  let service: AdminService;
  let httpTesting: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AdminService);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpTesting.verify();
  });

  it('should fetch organizations with query params when provided', () => {
    service.getOrganizations({ all: true, status: 'ACTIVE', search: 'acme' }).subscribe((orgs) => {
      expect(orgs.length).toBe(1);
    });

    const req = httpTesting.expectOne(
      (r) =>
        r.url === 'http://localhost:8080/api/v1/organizations' &&
        r.params.get('all') === 'true' &&
        r.params.get('status') === 'ACTIVE' &&
        r.params.get('search') === 'acme',
    );
    expect(req.request.method).toBe('GET');
    expect(req.request.withCredentials).toBe(true);

    req.flush({
      success: true,
      data: [{ id: 'o-1', name: 'Acme', slug: 'acme', status: 'ACTIVE' }],
    });
  });

  it('should create, update metadata, and update organization status', () => {
    service
      .createOrganization({
        name: 'Acme',
        slug: 'acme',
        legalName: 'Acme Corp',
        industry: 'Software',
        email: 'ops@acme.io',
      })
      .subscribe((org) => {
        expect(org.legalName).toBe('Acme Corp');
      });

    const createReq = httpTesting.expectOne('http://localhost:8080/api/v1/organizations');
    expect(createReq.request.method).toBe('POST');
    expect(createReq.request.body).toEqual({
      name: 'Acme',
      slug: 'acme',
      legalName: 'Acme Corp',
      industry: 'Software',
      email: 'ops@acme.io',
    });
    createReq.flush({
      success: true,
      data: { id: 'o-1', name: 'Acme', slug: 'acme', legalName: 'Acme Corp' },
    });

    service.updateOrganizationStatus('o-1', 'SUSPENDED').subscribe((org) => {
      expect(org.status).toBe('SUSPENDED');
    });

    const statusReq = httpTesting.expectOne(
      'http://localhost:8080/api/v1/organizations/o-1/status?status=SUSPENDED',
    );
    expect(statusReq.request.method).toBe('PATCH');
    expect(statusReq.request.withCredentials).toBe(true);
    statusReq.flush({
      success: true,
      data: { id: 'o-1', name: 'Acme', slug: 'acme', status: 'SUSPENDED' },
    });
  });

  it('should perform organization member CRUD and role updates against /organizations/:orgId/members', () => {
    service.getOrganizationMembers('o-1').subscribe((members) => {
      expect(members.length).toBe(1);
    });
    const listReq = httpTesting.expectOne('http://localhost:8080/api/v1/organizations/o-1/members');
    expect(listReq.request.method).toBe('GET');
    listReq.flush({
      success: true,
      data: [
        {
          id: 'm-1',
          organizationId: 'o-1',
          userId: 'u-1',
          userName: 'Ada',
          userEmail: 'ada@acme.io',
          status: 'ACTIVE',
          defaultOrganization: true,
          roles: ['ADMIN'],
        },
      ],
    });

    service
      .addOrganizationMember('o-1', {
        userId: 'u-2',
        status: 'PENDING',
        defaultOrganization: false,
        roleIds: ['r-1'],
      })
      .subscribe((m) => expect(m.userId).toBe('u-2'));
    const addReq = httpTesting.expectOne('http://localhost:8080/api/v1/organizations/o-1/members');
    expect(addReq.request.method).toBe('POST');
    expect(addReq.request.body).toEqual({
      userId: 'u-2',
      status: 'PENDING',
      defaultOrganization: false,
      roleIds: ['r-1'],
    });
    addReq.flush({
      success: true,
      data: {
        id: 'm-2',
        organizationId: 'o-1',
        userId: 'u-2',
        userName: 'Grace',
        userEmail: 'grace@acme.io',
        status: 'PENDING',
        defaultOrganization: false,
        roles: ['GUEST'],
      },
    });

    service
      .updateOrganizationMember('o-1', 'u-2', { status: 'ACTIVE', defaultOrganization: true })
      .subscribe((m) => expect(m.status).toBe('ACTIVE'));
    const patchReq = httpTesting.expectOne(
      'http://localhost:8080/api/v1/organizations/o-1/members/u-2',
    );
    expect(patchReq.request.method).toBe('PATCH');
    patchReq.flush({
      success: true,
      data: {
        id: 'm-2',
        organizationId: 'o-1',
        userId: 'u-2',
        userName: 'Grace',
        userEmail: 'grace@acme.io',
        status: 'ACTIVE',
        defaultOrganization: true,
        roles: ['GUEST'],
      },
    });

    service.setOrganizationMemberRoles('o-1', 'u-2', ['r-1']).subscribe((roles) => {
      expect(roles[0].code).toBe('ADMIN');
    });
    const roleReq = httpTesting.expectOne(
      'http://localhost:8080/api/v1/organizations/o-1/members/u-2/roles',
    );
    expect(roleReq.request.method).toBe('PUT');
    expect(roleReq.request.body).toEqual(['r-1']);
    roleReq.flush({
      success: true,
      data: [{ id: 'r-1', name: 'Administrator', code: 'ADMIN', systemRole: true }],
    });

    service.removeOrganizationMember('o-1', 'u-2').subscribe();
    const deleteReq = httpTesting.expectOne(
      'http://localhost:8080/api/v1/organizations/o-1/members/u-2',
    );
    expect(deleteReq.request.method).toBe('DELETE');
    deleteReq.flush({ success: true, data: null });
  });
});
