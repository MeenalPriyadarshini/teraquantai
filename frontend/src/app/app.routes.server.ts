import { RenderMode, ServerRoute } from '@angular/ssr';

export const serverRoutes: ServerRoute[] = [
  // Pages that load live catalogue data are client-rendered. Their API calls
  // require the browser's same-origin /api proxy and must not run at build time.
  { path: '', renderMode: RenderMode.Client },
  { path: 'solutions', renderMode: RenderMode.Client },
  { path: 'solutions/:slug', renderMode: RenderMode.Client },
  { path: 'reports', renderMode: RenderMode.Client },
  { path: 'reports/:slug', renderMode: RenderMode.Client },

  // Session-dependent pages are client-rendered; do not prerender user data.
  { path: 'account', renderMode: RenderMode.Client },
  { path: 'account/orders', renderMode: RenderMode.Client },
  { path: 'checkout', renderMode: RenderMode.Client },
  { path: 'admin', renderMode: RenderMode.Client },
  { path: 'login', renderMode: RenderMode.Client },
  { path: 'signup', renderMode: RenderMode.Client },
  { path: 'verify-email', renderMode: RenderMode.Client },
  { path: 'forgot-password', renderMode: RenderMode.Client },
  { path: 'reset-password', renderMode: RenderMode.Client },
  { path: 'cart', renderMode: RenderMode.Client },

  // Content-only routes can still be prerendered for fast delivery and SEO.
  { path: '**', renderMode: RenderMode.Prerender },
];
