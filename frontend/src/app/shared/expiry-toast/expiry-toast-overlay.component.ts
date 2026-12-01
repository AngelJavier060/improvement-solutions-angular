import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { NavigationEnd, Router } from '@angular/router';
import { Subscription, filter } from 'rxjs';
import { AuthService } from '../../core/services/auth.service';
import { BusinessService } from '../../services/business.service';
import { ExpiryToastService } from './expiry-toast.service';

@Component({
  selector: 'app-expiry-toast-overlay',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './expiry-toast-overlay.component.html',
  styleUrls: ['./expiry-toast-overlay.component.scss']
})
export class ExpiryToastOverlayComponent implements OnInit, OnDestroy {
  private navSub?: Subscription;
  private lastKey = '';

  constructor(
    private router: Router,
    private auth: AuthService,
    private businessService: BusinessService,
    public toast: ExpiryToastService
  ) {}

  ngOnInit(): void {
    this.navSub = this.router.events
      .pipe(filter((e): e is NavigationEnd => e instanceof NavigationEnd))
      .subscribe(e => this.onRoute(e.urlAfterRedirects || e.url));
    this.onRoute(this.router.url);
  }

  ngOnDestroy(): void {
    this.navSub?.unsubscribe();
  }

  private onRoute(url: string): void {
    const path = (url || '').split('?')[0];
    const match = path.match(/^\/usuario\/([^/]+)(?:\/([^/]+))?/);
    if (!match || !this.auth.isLoggedIn()) return;
    const ruc = decodeURIComponent(match[1]);
    const moduleName = match[2] || 'welcome';
    const user = this.auth.getCurrentUser();
    const business = (user?.businesses || []).find((b: any) => String(b?.ruc) === ruc);
    const businessId = Number(business?.id);
    if (!businessId) return;
    const day = new Date().toISOString().slice(0, 10);
    const key = `${businessId}:${moduleName}:${day}`;
    if (key === this.lastKey) return;
    if (sessionStorage.getItem('expiry-toast:' + key)) return;
    this.lastKey = key;
    this.businessService.inboxExpiryAlerts(businessId).subscribe({
      next: (res) => {
        const items = (res?.items || []).filter((it: any) =>
          it && (it.daysLeft === 10 || it.daysLeft === 5 || it.daysLeft === 0));
        if (!items.length) return;
        sessionStorage.setItem('expiry-toast:' + key, '1');
        this.toast.show(items.map((it: any) => ({
          module: it.module,
          subject: it.subject,
          document: it.document,
          daysLeft: it.daysLeft
        })));
      },
      error: () => {}
    });
  }
}
