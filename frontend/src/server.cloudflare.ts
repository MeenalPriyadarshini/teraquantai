import { AngularAppEngine, createRequestHandler } from '@angular/ssr';

const angularApp = new AngularAppEngine();
const handleAngularRequest = (request: Request) => angularApp.handle(request);

/**
 * Angular CLI uses this handler while building and prerendering the application.
 */
export const reqHandler = createRequestHandler(handleAngularRequest);

const BACKEND_ORIGIN = 'https://teraquantai.onrender.com';

async function proxyApiRequest(request: Request): Promise<Response> {
  const incomingUrl = new URL(request.url);
  const upstreamUrl = new URL(
    `${incomingUrl.pathname}${incomingUrl.search}`,
    BACKEND_ORIGIN,
  );

  // Clone the original request onto the fixed backend origin. This preserves
  // the method, body, cookies, CSRF header and other request headers.
  const upstreamRequest = new Request(upstreamUrl, request);

  // Do not follow backend redirects inside the Worker: return the original
  // redirect and its Set-Cookie headers to the browser.
  return fetch(upstreamRequest, { redirect: 'manual' });
}

export default {
  async fetch(request: Request): Promise<Response> {
    const pathname = new URL(request.url).pathname;

    if (pathname === '/api' || pathname.startsWith('/api/')) {
      return proxyApiRequest(request);
    }

    const response = await handleAngularRequest(request);
    return response ?? new Response('Not Found', { status: 404 });
  },
};
