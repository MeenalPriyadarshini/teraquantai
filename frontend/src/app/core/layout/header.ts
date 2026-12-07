import { Component, inject, signal, PLATFORM_ID } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';
import { Icon } from '../../shared/ui/icon';
import { Logo } from '../../shared/ui/logo';
import { NAV } from '../config/site.config';
import { CartService } from '../services/cart.service';
import { AuthService } from '../services/auth.service';

@Component({
  selector: 'app-header',
  imports: [RouterLink, RouterLinkActive, Icon, Logo],
  templateUrl: './header.html',
})
export class Header {
  protected readonly nav = NAV;
  protected readonly cart = inject(CartService);
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly platformId = inject(PLATFORM_ID);
  protected readonly signingOut = signal(false);
  protected readonly accountMenuOpen = signal(false);

  constructor() {
    // Session cookies are browser-managed. Avoid calling the relative API URL
    // while Angular is prerendering pages at build time or rendering on the server.
    if (isPlatformBrowser(this.platformId)) {
      this.auth.loadCurrentUser().subscribe({ error: () => undefined });
    }
  }

  protected accountInitials(): string {
    const user = this.auth.user();
    const displayName = user?.displayName?.trim();
    const source = displayName || (user?.email?.split('@')[0] ?? 'user');
    const parts = source.split(/[\\s._-]+/).filter(Boolean);
    return (parts.length > 1
      ? parts.slice(0, 2).map((part) => part[0]).join('')
      : source.slice(0, 2)).toUpperCase();
  }

  protected toggleAccountMenu(): void { this.accountMenuOpen.update((open) => !open); }

  protected signOut(): void {
    if (this.signingOut()) return;
    this.signingOut.set(true);
    this.auth.logout().subscribe({
      next: () => { this.signingOut.set(false); this.accountMenuOpen.set(false); this.router.navigateByUrl('/'); },
      error: () => this.signingOut.set(false),
    });
  }
  protected readonly menuOpen = signal(false);

  protected toggle(): void { this.menuOpen.update((v) => !v); }
  protected close(): void { this.menuOpen.set(false); }
}
