import { CommonModule } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { LogoComponent } from '../../components/logo/logo';
import { AuthModalService } from '../../core/services/auth-modal.service';
import { AuthService } from '../../core/services/auth.service';

export type PreviewTabId = 'workbench' | 'ai' | 'workflows' | 'rbac';

interface FeatureItem {
  title: string;
  tag: string;
  description: string;
  icon: 'terminal' | 'folder' | 'sliders' | 'code' | 'check' | 'bolt' | 'sparkle' | 'shield';
  highlight?: boolean;
}

interface UseCaseItem {
  id: string;
  role: string;
  headline: string;
  summary: string;
  bullets: string[];
  route: string;
  ctaLabel: string;
}

@Component({
  selector: 'app-landing-page',
  standalone: true,
  imports: [CommonModule, RouterLink, LogoComponent],
  templateUrl: './landing-page.component.html',
  styleUrl: './landing-page.component.css',
})
export class LandingPageComponent {
  readonly authService = inject(AuthService);
  private readonly authModalService = inject(AuthModalService);
  private readonly router = inject(Router);

  readonly activePreviewTab = signal<PreviewTabId>('workbench');
  readonly activeUseCaseId = signal<string>('backend');

  readonly previewTabs: { id: PreviewTabId; label: string }[] = [
    { id: 'workbench', label: 'Request Workbench' },
    { id: 'ai', label: 'AI Assistant' },
    { id: 'workflows', label: 'Workflows' },
    { id: 'rbac', label: 'Access & History' },
  ];

  readonly platformHighlights = [
    { value: '1-Click', label: 'Environment Switching' },
    { value: 'Chained', label: 'Multi-Step Workflows' },
    { value: 'Gated', label: 'AI Action Approvals' },
    { value: 'Scoped', label: 'Team Access & Audits' },
  ];

  readonly features: FeatureItem[] = [
    {
      title: 'Multi-Tab Request Workbench',
      tag: 'Core',
      description:
        'Work across multiple requests side by side with any HTTP method, custom headers, query params, Bearer, Basic, or API-Key auth, formatted or raw response inspection, execution history, and one-click cURL, Fetch, or Java snippets.',
      icon: 'terminal',
      highlight: true,
    },
    {
      title: 'Approval-Gated AI Assistant',
      tag: 'AI Copilot',
      description:
        'Ask questions about your project, draft new endpoints, or diagnose slow responses right from chat. Read-only lookups happen immediately, while creating data or calling live endpoints pauses for your explicit confirmation.',
      icon: 'sparkle',
      highlight: true,
    },
    {
      title: 'Projects, Folders & Imports',
      tag: 'Workspace',
      description:
        'Group endpoints by service or feature inside projects and nested folders. Assign Owner, Editor, Member, or Viewer access, import existing Postman or OpenAPI definitions, and export anytime.',
      icon: 'folder',
    },
    {
      title: 'Environments & Variables',
      tag: 'Config',
      description:
        'Separate local, staging, and production values per project. Drop {{variable}} placeholders into URLs, headers, query params, or bodies and switch targets without editing every request.',
      icon: 'sliders',
    },
    {
      title: 'Pre- & Post-Request Scripting',
      tag: 'Scripting',
      description:
        'Run lightweight JavaScript before a call goes out or right after the response arrives to set dynamic values, check outputs, and capture debug logs safely in an isolated environment.',
      icon: 'code',
    },
    {
      title: 'Automated Test Suites',
      tag: 'Quality',
      description:
        'Attach repeatable test cases and status checks to any endpoint. Run full suites against any environment and inspect per-case pass/fail results, response times, and assertion errors.',
      icon: 'check',
    },
    {
      title: 'Chained Workflows & Monitors',
      tag: 'Automation',
      description:
        'Connect API calls in ordered flows where one response feeds variables into the next. Choose stop-on-failure or continue-on-error rules, and schedule recurring checks with email alerts.',
      icon: 'bolt',
    },
    {
      title: 'Team Roles & Change History',
      tag: 'Governance',
      description:
        'Separate teams into organizations and projects, tailor custom roles down to individual actions (read, create, update, delete, execute, export), and inspect before/after diffs with CSV export.',
      icon: 'shield',
    },
  ];

  readonly useCases: UseCaseItem[] = [
    {
      id: 'backend',
      role: 'API & Backend Developers',
      headline: 'Debug local and staging endpoints without clutter.',
      summary:
        'Keep every service folder, auth header, environment variable, and past request run organized by project instead of lost in terminal history.',
      bullets: [
        'Test ad-hoc or saved requests with instant {{baseUrl}} substitution',
        'Copy ready-to-run cURL, Fetch, or Java HttpRequest snippets in one click',
        'Review execution history, latency, response size, and script output together',
      ],
      route: '/workspace',
      ctaLabel: 'Open Workbench',
    },
    {
      id: 'qa',
      role: 'QA & Test Engineers',
      headline: 'Turn repetitive manual checks into repeatable flows.',
      summary:
        'Verify real user journeys end-to-end by chaining login, create, fetch, and cleanup requests with automated status and payload checks.',
      bullets: [
        'Attach reusable test cases per endpoint and run suites per environment',
        'Pass tokens or created IDs automatically from one workflow step to the next',
        'Schedule recurring workflow monitors and get alerted when a flow fails',
      ],
      route: '/workflows',
      ctaLabel: 'Explore Workflows',
    },
    {
      id: 'admins',
      role: 'Tech Leads & Platform Admins',
      headline: 'Share APIs across teams without over-granting access.',
      summary:
        'Keep staging, internal, and customer-facing APIs neatly separated with clear ownership, fine-grained roles, and complete change visibility.',
      bullets: [
        'Assign teammates to organizations and projects with Owner, Editor, Member, or Viewer access',
        'Build custom roles covering only the specific actions each team needs',
        'See exactly who changed an endpoint, variable, or role with before/after diffs',
      ],
      route: '/admin',
      ctaLabel: 'Open Admin Console',
    },
    {
      id: 'ai',
      role: 'AI-First Developer Teams',
      headline: 'Speed up drafting and triage while staying in control.',
      summary:
        'Delegate endpoint inspection, drafting, and error analysis to the assistant while keeping every write or live call behind explicit approval.',
      bullets: [
        'Inspect existing project endpoints and environments straight from conversation',
        'Review proposed mutating or live-execution actions before anything runs',
        'Keep session context and approval history attached to the project',
      ],
      route: '/ai',
      ctaLabel: 'Try AI Copilot',
    },
  ];

  readonly selectedUseCase = computed(
    () => this.useCases.find((u) => u.id === this.activeUseCaseId()) ?? this.useCases[0],
  );

  readonly steps = [
    {
      num: '01',
      title: 'Bring Your APIs In',
      description:
        'Create a project, invite your teammates, set up local or staging environments, or import an existing Postman or OpenAPI collection.',
    },
    {
      num: '02',
      title: 'Run, Script & Chain',
      description:
        'Send requests across parallel tabs, automate setup and checks with scripts and test suites, and wire endpoints into multi-step workflows.',
    },
    {
      num: '03',
      title: 'Share, Monitor & Review',
      description:
        'Schedule recurring workflow checks with alerts, control who can edit or execute endpoints, and track every change in the project history.',
    },
  ];

  readonly safetyGuarantees = [
    {
      title: 'Protected Sessions',
      description:
        'Signed-in sessions are kept in secure server-managed cookies rather than browser storage, keeping credentials out of client-side scripts.',
    },
    {
      title: 'Controlled Outbound Calls',
      description:
        'Execution stays scoped to HTTP and HTTPS with configurable guardrails to block unintended access to private or internal addresses.',
    },
    {
      title: 'Isolated Request Scripts',
      description:
        'Pre- and post-request scripts run inside a locked-down sandbox with no access to your local files, system commands, or host processes.',
    },
    {
      title: 'Human Sign-Off on AI Actions',
      description:
        'Every AI tool action is ranked by risk. Read-only inspections run right away; anything that modifies data or hits a live API waits for approval.',
    },
  ];

  readonly developerScenarios = [
    'Microservice Debugging',
    'Auth Flow Chaining',
    'Localhost Testing',
    'Staging Regression Checks',
    'Collection Imports',
    'Scheduled Health Monitors',
    'Safe Team Onboarding',
    'Role-Scoped Collaboration',
    'AI-Assisted Triage',
    'Audit-Ready Change Logs',
  ];

  openSignup(): void {
    this.authModalService.openRegister();
  }

  openLogin(): void {
    this.authModalService.openLogin();
  }

  openAppRoute(route: string): void {
    if (this.authService.isAuthenticated()) {
      this.router.navigateByUrl(route);
      return;
    }
    this.authModalService.openLogin();
  }

  scrollToSection(sectionId: string): void {
    document.getElementById(sectionId)?.scrollIntoView({
      behavior: 'smooth',
      block: 'start',
    });
  }
}
