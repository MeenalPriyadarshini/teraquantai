import { Component, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';

type ContentSection = { heading: string; paragraphs: string[]; bullets?: string[] };

/**
 * Informational and policy pages. These are general website terms and should
 * be reviewed for the operating company's jurisdiction and actual practices
 * before being treated as final legal advice.
 */
@Component({
  selector: 'app-placeholder',
  imports: [RouterLink],
  template: `
    <section class="container-page py-12 sm:py-16">
      <header class="mx-auto max-w-3xl">
        <p class="text-xs font-bold uppercase tracking-[0.16em] text-brand-700">TerraQuantAI</p>
        <h1 class="mt-2 text-3xl font-extrabold tracking-tight text-ink-900 sm:text-4xl">{{ title }}</h1>
        @if (pageKey !== 'contact') {
          <p class="mt-3 text-sm text-ink-500">General information about our platform, services and policies.</p>
        }
      </header>

      @if (pageKey === 'contact') {
        <!-- Intentionally left empty until the company supplies official contact details. -->
      } @else {
        <article class="prose-content mx-auto mt-9 max-w-3xl rounded-2xl border border-brand-100 bg-white/85 p-6 shadow-soft sm:p-9">
          @if (pageKey === 'about') {
            <h2>About TerraQuantAI</h2>
            <p>TerraQuantAI is a digital platform for discovering and accessing data-informed reports, forecasts and market intelligence across areas such as agriculture, energy, commodities and other industries.</p>
            <p>Our aim is to make specialized analytical outputs easier to discover and use. Customers can review the information provided for each offering, purchase available reports and access eligible deliverables through their accounts.</p>
            <h2>Our approach</h2>
            <p>We focus on presenting analytical outputs in a clear and practical format. Each product may have its own subject, methodology, coverage period, publication date and limitations. Customers should review the product description before purchasing.</p>
            <h2>Using the platform</h2>
            <p>Platform features and available products may change over time. We work to keep information useful and current, but do not promise that every feature or product will always be available.</p>
          } @else if (pageKey === 'resources') {
            <h2>Resources and insights</h2>
            <p>This section is intended to provide general information that helps visitors understand market intelligence, forecasts and the reports available through TerraQuantAI.</p>
            <h2>Using analytical information</h2>
            <p>Reports should be considered alongside other relevant information, current market conditions and the reader's own assessment. Historical observations and model outputs do not guarantee future results.</p>
            <h2>Product information</h2>
            <p>For details about a particular report, including its scope, coverage period, format and price, refer to that product's listing before placing an order.</p>
          } @else if (pageKey === 'resources/faqs') {
            <h2>What does TerraQuantAI offer?</h2>
            <p>TerraQuantAI provides access to analytical reports, forecasts and market intelligence products. The exact content and format are described on each product page.</p>
            <h2>Am I purchasing an AI model?</h2>
            <p>No. A product listing represents the report or other deliverable described on that page, not ownership of the underlying model, source code or data infrastructure.</p>
            <h2>How do I access a purchased report?</h2>
            <p>Where digital delivery is available, eligible purchases can be accessed through the account and order features described on the platform.</p>
            <h2>Are forecasts guaranteed?</h2>
            <p>No. Forecasts and analytical outputs are estimates based on assumptions, models and available information. Actual outcomes may differ.</p>
            <h2>Where can I find pricing and coverage details?</h2>
            <p>Review the individual product listing. It should provide the applicable price, subject, coverage period and deliverable details.</p>
          } @else if (pageKey === 'privacy') {
            <p class="text-sm text-ink-500">General privacy information. The final policy should be reviewed against the company's actual data practices and applicable law.</p>
            <h2>Information we may collect</h2>
            <p>Depending on how you use the platform, information may include account details such as your name and email address, order and transaction records, support communications, and technical information required to operate and secure the service.</p>
            <h2>How information may be used</h2>
            <ul><li>To create and manage accounts and authenticate users.</li><li>To process orders, payments and access to purchased deliverables.</li><li>To provide service-related messages, including account and transaction notices.</li><li>To maintain platform security, prevent misuse and troubleshoot issues.</li><li>To improve the platform and meet applicable legal obligations.</li></ul>
            <h2>Sharing and service providers</h2>
            <p>Information may be processed by service providers that support hosting, database operations, email delivery, payment processing and file storage. Such providers should receive only the information needed to perform their services and should handle it under applicable contractual and legal requirements.</p>
            <h2>Retention and security</h2>
            <p>Information should be retained only for as long as reasonably necessary for the purposes described above, including legal, accounting and security needs. Reasonable technical and organizational safeguards are used, but no internet transmission or storage system can be guaranteed to be completely secure.</p>
            <h2>Your choices and rights</h2>
            <p>Depending on your location, you may have rights to request access, correction or deletion of personal information, or to object to certain processing. Applicable rights and procedures depend on local law.</p>
            <h2>Changes to this policy</h2>
            <p>This policy may be updated as the platform and its practices evolve. The updated version will be published on this page.</p>
          } @else if (pageKey === 'terms') {
            <p class="text-sm text-ink-500">These general terms describe basic rules for using the platform. They should be reviewed and adapted for the operating company and applicable jurisdiction before launch.</p>
            <h2>Acceptance and eligibility</h2>
            <p>By accessing or using TerraQuantAI, you agree to these terms and any policies referenced on the platform. You must be legally capable of entering into a binding agreement to make purchases or create an account.</p>
            <h2>Accounts and security</h2>
            <p>You are responsible for providing accurate account information, keeping your sign-in credentials confidential and promptly notifying the platform of suspected unauthorized use. You are responsible for activity carried out through your account, subject to applicable law.</p>
            <h2>Products and orders</h2>
            <p>Product pages describe the available report or digital deliverable, including its subject, scope, coverage period and price. An order is subject to successful completion of the checkout and payment process and any confirmation shown by the platform.</p>
            <h2>Digital deliverables and permitted use</h2>
            <p>Unless a product page or separate written agreement says otherwise, purchased reports are licensed for the purchaser's own internal, personal or business use. You must not resell, redistribute, publicly publish or commercially exploit a deliverable as a standalone product without prior written permission.</p>
            <h2>Acceptable use</h2>
            <p>You must not misuse the platform, attempt unauthorized access, interfere with its operation, upload malicious code, misrepresent your identity or use the service in violation of applicable law.</p>
            <h2>Intellectual property</h2>
            <p>The platform, its branding, software, design and underlying materials are protected by applicable intellectual-property laws. A purchase grants only the rights expressly stated for the purchased deliverable; it does not transfer ownership of the platform, models, source code or underlying systems.</p>
            <h2>Availability and changes</h2>
            <p>We may update, suspend or discontinue features or products. We will make reasonable efforts to maintain access, but uninterrupted availability cannot be guaranteed.</p>
            <h2>Disclaimers and liability</h2>
            <p>To the extent permitted by law, the platform and its analytical outputs are provided without a guarantee of uninterrupted service, accuracy or suitability for a particular decision. Nothing in these terms excludes rights or liabilities that cannot lawfully be excluded.</p>
            <h2>Changes and governing law</h2>
            <p>These terms may be updated from time to time. The governing law, dispute-resolution process and any mandatory consumer protections must be determined by the operating company and applicable jurisdiction.</p>
          } @else if (pageKey === 'refund-policy') {
            <p class="text-sm text-ink-500">This is a general policy outline for digital reports. The final policy must be checked against applicable consumer-protection and e-commerce laws.</p>
            <h2>Digital products</h2>
            <p>Products offered through TerraQuantAI may be digital reports or other electronic deliverables. Please review the product description, coverage period, format and price carefully before placing an order.</p>
            <h2>When to contact us</h2>
            <p>If you are charged more than once, cannot access a confirmed purchase, receive a file that is damaged or materially different from the product description, or believe a payment was processed incorrectly, raise the issue through the support channel made available by the company.</p>
            <h2>Review of requests</h2>
            <p>Requests will be reviewed using the order and payment information available. Where a refund or other remedy is required by applicable law, it will be provided in accordance with that law. Any voluntary refund conditions will be displayed with the relevant product or checkout information.</p>
            <h2>Processing time</h2>
            <p>Where a refund is approved, the time for the funds to appear may depend on the payment provider and the customer's bank or payment method.</p>
          } @else if (pageKey === 'disclaimer') {
            <h2>Informational purposes only</h2>
            <p>Content, reports, forecasts, estimates and other analytical outputs available through TerraQuantAI are provided for general informational purposes. They are not a promise, guarantee or certainty of future outcomes.</p>
            <h2>No professional advice</h2>
            <p>Platform content does not constitute financial, investment, legal, tax, agricultural, engineering or other professional advice. You should make your own assessment and seek qualified independent advice where appropriate before making consequential decisions.</p>
            <h2>Forecasts and limitations</h2>
            <p>Forecasts and model-generated outputs depend on data availability, assumptions, methodologies and conditions that may change. Data may be incomplete, delayed, revised or inaccurate. Actual market conditions and outcomes may differ materially from estimates.</p>
            <h2>No guarantee of accuracy or completeness</h2>
            <p>Reasonable efforts may be made to prepare useful reports, but no representation or warranty is made that every item of information is accurate, complete, current or suitable for every purpose, except where such a representation cannot be excluded by law.</p>
            <h2>Third-party information</h2>
            <p>Some information may originate from third-party sources. TerraQuantAI does not necessarily control or independently verify all third-party information and is not responsible for external websites or services.</p>
            <h2>Independent decisions</h2>
            <p>You are responsible for evaluating information in light of your own circumstances and for decisions or actions you take based on platform content. Past performance or historical patterns do not guarantee future results.</p>
          } @else {
            <p>This page is being prepared. Please explore the available solutions or return to the home page.</p>
          }
          <p class="mt-8 border-t border-brand-100 pt-4 text-xs text-ink-500">Last updated: 8 December 2026. These general informational templates are not a substitute for legal review.</p>
        </article>
      }

      <div class="mx-auto mt-8 max-w-3xl">
        <a routerLink="/" class="text-sm font-semibold text-brand-800 hover:text-brand-600">← Back to home</a>
      </div>
    </section>
  `,
})
export class Placeholder {
  private readonly route = inject(ActivatedRoute);
  protected readonly title: string = this.route.snapshot.data['title'] ?? 'Information';
  protected readonly pageKey: string = this.route.snapshot.routeConfig?.path ?? '';
}
