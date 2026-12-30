import { Injectable, signal } from '@angular/core';

/**
 * Shared navigation shell UI state coordinating TopBar hamburger trigger and responsive Sidebar drawer.
 */
@Injectable({
  providedIn: 'root',
})
export class LayoutService {
  readonly mobileSidebarOpen = signal<boolean>(false);
  readonly desktopSidebarCollapsed = signal<boolean>(false);

  toggleMobileSidebar(): void {
    this.mobileSidebarOpen.update((open) => !open);
  }

  openMobileSidebar(): void {
    this.mobileSidebarOpen.set(true);
  }

  closeMobileSidebar(): void {
    this.mobileSidebarOpen.set(false);
  }

  toggleDesktopSidebar(): void {
    this.desktopSidebarCollapsed.update((collapsed) => !collapsed);
  }
}
