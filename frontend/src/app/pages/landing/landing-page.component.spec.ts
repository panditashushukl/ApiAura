import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { vi } from 'vitest';
import { AuthModalService } from '../../core/services/auth-modal.service';
import { AuthService } from '../../core/services/auth.service';
import { LandingPageComponent } from './landing-page.component';

describe('LandingPageComponent', () => {
  let isAuth: ReturnType<typeof signal<boolean>>;
  let openLoginSpy: ReturnType<typeof vi.fn>;
  let openRegisterSpy: ReturnType<typeof vi.fn>;

  beforeEach(async () => {
    isAuth = signal(false);
    openLoginSpy = vi.fn();
    openRegisterSpy = vi.fn();

    await TestBed.configureTestingModule({
      imports: [LandingPageComponent],
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            isAuthenticated: isAuth,
          },
        },
        {
          provide: AuthModalService,
          useValue: {
            openLogin: openLoginSpy,
            openRegister: openRegisterSpy,
          },
        },
      ],
    }).compileComponents();
  });

  it('renders hero, features, use cases, and triggers signup/login modals when signed out', () => {
    const fixture = TestBed.createComponent(LandingPageComponent);
    fixture.detectChanges();

    const el: HTMLElement = fixture.nativeElement;
    expect(el.textContent).toContain('One Aura.');
    expect(el.textContent).toContain('Multi-Tab Request Workbench');
    expect(el.textContent).toContain('Approval-Gated AI Assistant');
    expect(el.textContent).toContain('Team Roles & Change History');
    expect(el.textContent).not.toContain('Spring Boot');
    expect(el.textContent).not.toContain('PostgreSQL');
    expect(el.textContent).not.toContain('Angular 22');

    const getStartedBtn = el.querySelector('#landing-get-started-btn') as HTMLButtonElement;
    const signInBtn = el.querySelector('#landing-sign-in-btn') as HTMLButtonElement;
    getStartedBtn.click();
    signInBtn.click();

    expect(openRegisterSpy).toHaveBeenCalledTimes(1);
    expect(openLoginSpy).toHaveBeenCalledTimes(1);
  });

  it('switches interactive preview tabs and use cases', () => {
    const fixture = TestBed.createComponent(LandingPageComponent);
    fixture.detectChanges();

    const el: HTMLElement = fixture.nativeElement;
    (el.querySelector('#preview-tab-ai') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(el.textContent).toContain('Proposed Action: Run POST /api/v1/orders');

    (el.querySelector('#preview-tab-workflows') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(el.textContent).toContain('Pipeline: Checkout Regression Suite');

    (el.querySelector('#preview-tab-rbac') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(el.textContent).toContain('Change History Diff');

    (el.querySelector('#use-case-btn-qa') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(el.textContent).toContain('Turn repetitive manual checks into repeatable flows.');
  });

  it('shows Open Workbench CTA and navigates when authenticated', () => {
    isAuth.set(true);
    const router = TestBed.inject(Router);
    const navigateSpy = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);

    const fixture = TestBed.createComponent(LandingPageComponent);
    fixture.detectChanges();

    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('#landing-open-workbench-btn')).toBeTruthy();

    fixture.componentInstance.openAppRoute('/workflows');
    expect(navigateSpy).toHaveBeenCalledWith('/workflows');
  });
});
