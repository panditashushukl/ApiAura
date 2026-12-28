import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { App } from './app';
import { AuthService } from './core/services/auth.service';

describe('App', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
  });

  it('should create the app', () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    expect(app).toBeTruthy();
  });

  it('should render topbar with brand and buttons', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Api');
    expect(compiled.textContent).toContain('Aura');
    expect(compiled.textContent).toContain('Login');
    expect(compiled.textContent).toContain('Signup');
  });

  it('should omit sidebar when unauthenticated and render it when signed in', async () => {
    const authService = TestBed.inject(AuthService);
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('app-sidebar')).toBeNull();

    authService.currentUser.set({
      id: 'u-1',
      name: 'Dev User',
      email: 'dev@example.com',
      roles: ['GUEST'],
    });
    fixture.detectChanges();
    expect(compiled.querySelector('app-sidebar')).toBeTruthy();
  });
});
