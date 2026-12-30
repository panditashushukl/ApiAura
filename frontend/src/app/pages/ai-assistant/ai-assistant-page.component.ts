import { CommonModule } from '@angular/common';
import { Component, OnInit, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AiCopilotPanelComponent } from '../../components/ai-copilot/ai-copilot-panel.component';
import { EnvironmentDto } from '../../core/models/workspace.models';
import { AiChatService } from '../../core/services/ai-chat.service';
import { AuthService } from '../../core/services/auth.service';
import { WorkspaceService } from '../../core/services/workspace.service';

@Component({
  selector: 'app-ai-assistant-page',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, AiCopilotPanelComponent],
  templateUrl: './ai-assistant-page.component.html',
})
export class AiAssistantPageComponent implements OnInit {
  private readonly workspaceService = inject(WorkspaceService);
  readonly aiChatService = inject(AiChatService);
  readonly authService = inject(AuthService);

  readonly projects = this.workspaceService.projects;
  readonly selectedProjectId = this.workspaceService.activeProjectId;
  readonly environments = signal<EnvironmentDto[]>([]);
  readonly selectedEnvironmentId = signal<string | null>(null);

  readonly sessions = this.aiChatService.sessions;
  readonly activeSession = this.aiChatService.activeSession;

  constructor() {
    effect(() => {
      const pid = this.selectedProjectId();
      if (pid) {
        this.workspaceService.getEnvironments(pid).subscribe({
          next: (envs) => {
            this.environments.set(envs);
            const def = envs.find((e) => e.isDefault) ?? envs[0] ?? null;
            this.selectedEnvironmentId.set(def ? def.id : null);
          },
          error: () => {
            this.environments.set([]);
            this.selectedEnvironmentId.set(null);
          },
        });
      } else {
        this.environments.set([]);
        this.selectedEnvironmentId.set(null);
      }
    });
  }

  ngOnInit(): void {
    if (this.projects().length === 0) {
      this.workspaceService.getMyProjects().subscribe();
    }
  }

  onProjectChange(projectId: string): void {
    this.workspaceService.activeProjectId.set(projectId);
  }

  createNewSession(): void {
    const pid = this.selectedProjectId();
    if (!pid) return;
    this.aiChatService
      .createSession(pid, { environmentId: this.selectedEnvironmentId() })
      .subscribe();
  }

  selectSession(sessionId: string): void {
    this.aiChatService.loadSession(sessionId).subscribe();
  }

  archiveSession(sessionId: string, event: Event): void {
    event.stopPropagation();
    this.aiChatService.archiveSession(sessionId).subscribe();
  }
}
