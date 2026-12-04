import { Injectable, PLATFORM_ID, computed, effect, inject, signal } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { Product } from '../../shared/models/catalog.models';
import { AuthService } from './auth.service';

export interface CartItem {
  productId: string;
  slug: string;
  title: string;
  /** Integer paise copied for display only; the backend recalculates at checkout. */
  pricePaise: number | null;
  currency: 'INR';
}

const GUEST_KEY = 'tq-cart-guest-v1';
const LEGACY_SHARED_KEY = 'tq-cart-v2';

function userCartKey(userId: string): string {
  return `tq-cart-user-${userId}-v1`;
}

function isCartItem(value: unknown): value is CartItem {
  if (!value || typeof value !== 'object') return false;
  const item = value as Partial<CartItem>;
  const validPrice = item.pricePaise === null
    || (typeof item.pricePaise === 'number' && Number.isSafeInteger(item.pricePaise) && item.pricePaise >= 0);
  return typeof item.productId === 'string'
    && typeof item.slug === 'string'
    && typeof item.title === 'string'
    && validPrice
    && item.currency === 'INR';
}

/** Browser cart partitioned by authenticated user; backend revalidates product state and price. */
@Injectable({ providedIn: 'root' })
export class CartService {
  private readonly browser = isPlatformBrowser(inject(PLATFORM_ID));
  private readonly auth = inject(AuthService);
  private readonly _items = signal<CartItem[]>([]);
  private activeStorageKey = '';
  private sessionReady = false;

  readonly items = this._items.asReadonly();
  readonly count = computed(() => this._items().length);
  readonly total = computed(() => {
    const items = this._items();
    return items.some((item) => item.pricePaise == null)
      ? null
      : items.reduce((sum, item) => sum + (item.pricePaise ?? 0), 0);
  });

  constructor() {
    if (!this.browser) return;

    // The old key was shared by every account, so it cannot safely be assigned
    // to any one customer. Retire it rather than leak one account's cart.
    try { localStorage.removeItem(LEGACY_SHARED_KEY); } catch { /* Ignore storage errors. */ }

    // Resolve the server session before selecting a storage partition.
    this.auth.loadCurrentUser().subscribe({
      next: () => {
        this.sessionReady = true;
        this.activateForUser(this.auth.user()?.id ?? null);
      },
      error: () => {
        this.sessionReady = true;
        this.activateForUser(null);
      },
    });

    // Login/logout/account switching changes the active cart partition.
    effect(() => {
      const userId = this.auth.user()?.id ?? null;
      if (!this.sessionReady) return;
      this.activateForUser(userId);
    });

    // Persist only to the currently selected guest/account key.
    effect(() => {
      const items = this._items();
      if (!this.browser || !this.sessionReady || !this.activeStorageKey) return;
      try { localStorage.setItem(this.activeStorageKey, JSON.stringify(items)); }
      catch { /* Ignore storage errors. */ }
    });
  }

  private activateForUser(userId: string | null): void {
    const nextKey = userId ? userCartKey(userId) : GUEST_KEY;
    if (nextKey === this.activeStorageKey) return;

    this.activeStorageKey = nextKey;
    try {
      const raw = localStorage.getItem(nextKey);
      if (!raw) {
        this._items.set([]);
        return;
      }
      const parsed: unknown = JSON.parse(raw);
      this._items.set(Array.isArray(parsed) ? parsed.filter(isCartItem) : []);
    } catch {
      this._items.set([]);
    }
  }

  /** Merge the current guest cart into the signed-in customer's own cart after a successful login. */
  mergeGuestIntoUser(userId: string): void {
    if (!this.browser || !userId) return;
    this.activateForUser(userId);

    let guestItems: CartItem[] = [];
    try {
      const raw = localStorage.getItem(GUEST_KEY);
      if (raw) {
        const parsed: unknown = JSON.parse(raw);
        guestItems = Array.isArray(parsed) ? parsed.filter(isCartItem) : [];
      }
    } catch { /* Ignore an invalid guest cart. */ }

    const merged = [...this._items()];
    for (const item of guestItems) {
      if (!merged.some((existing) => existing.productId === item.productId)) merged.push(item);
    }
    this._items.set(merged);
    try { localStorage.removeItem(GUEST_KEY); } catch { /* Ignore storage errors. */ }
  }

  has(slug: string | undefined): boolean {
    return !!slug && this._items().some((item) => item.slug === slug);
  }

  add(product: Product): void {
    if (!this.auth.isAuthenticated()) return;
    // Published but unpriced products may be placed in the cart for the
    // customer journey preview. Checkout stays blocked until the server prices it.
    if (product.status !== 'published') return;
    if (this._items().some((item) => item.productId === product.id)) return;
    this._items.update((items) => [...items, {
      productId: product.id,
      slug: product.slug,
      title: product.title,
      pricePaise: product.pricePaise,
      currency: product.currency,
    }]);
  }

  remove(productId: string): void {
    this._items.update((items) => items.filter((item) => item.productId !== productId));
  }

  clear(): void { this._items.set([]); }
}
