import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { LayoutService } from '../../core/services/layout.service';
import { LogoComponent } from '../logo/logo';

@Component({
  selector: 'app-sidebar',
  standalone: true,
  imports: [RouterLink, RouterLinkActive, LogoComponent],
  templateUrl: './sidebar.html',
  styleUrl: './sidebar.css',
})
export class SidebarComponent {
  protected readonly authService = inject(AuthService);
  protected readonly layoutService = inject(LayoutService);

  readonly collapsed = this.layoutService.desktopSidebarCollapsed;
  readonly mobileOpen = this.layoutService.mobileSidebarOpen;

  toggleCollapsed(): void {
    this.layoutService.toggleDesktopSidebar();
  }

  closeMobile(): void {
    this.layoutService.closeMobileSidebar();
  }
}
