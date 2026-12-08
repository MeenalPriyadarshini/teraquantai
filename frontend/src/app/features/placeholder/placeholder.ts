import { Component, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';

/** Concise informational and policy pages; review against actual practices and applicable law. */
@Component({
  selector: 'app-placeholder',
  imports: [RouterLink],
  template: `
    <section class="container-page py-12 sm:py-16">
      <header class="mx-auto max-w-3xl">
        <p class="text-xs font-bold uppercase tracking-[0.16em] text-brand-700">TerraQuantAI</p>
        <h1 class="mt-2 text-3xl font-extrabold tracking-tight text-ink-900 sm:text-4xl">{{ title }}</h1>
        @if (pageKey !== 'contact') {
          <p class="mt-3 text-sm text-ink-500">Clear information about the platform and its policies.</p>
        }
      </header>

      @if (pageKey === 'contact') {
        <article class="mx-auto mt-8 max-w-3xl rounded-2xl border border-brand-100 bg-white p-6 sm:p-8">
          <h2 class="text-lg font-bold text-ink-900">Email</h2>
          <a class="mt-2 inline-block text-brand-800 underline underline-offset-4" href="mailto:terraquantai@gamil.com">terraquantai@gamil.com</a>
        </article>
      } @else {
        <article class="mx-auto mt-8 max-w-3xl space-y-7 rounded-2xl border border-brand-100 bg-white/85 p-6 shadow-soft sm:p-8">
          @if (pageKey === 'about') {
            <section><h2>What we do</h2><ul>
              <li>TerraQuantAI provides digital reports, forecasts and market intelligence.</li>
              <li>Coverage includes agriculture, energy, commodities and industry.</li>
              <li>Each listing explains its subject, market and coverage period.</li>
            </ul></section>
            <section><h2>Our approach</h2><ul>
              <li>Present analytical outputs in a clear, practical format.</li>
              <li>Make available reports easy to browse and access.</li>
              <li>Expand the catalogue as new reports become available.</li>
            </ul></section>
            <section><h2>What we provide</h2><ul>
              <li>Reports and analytical deliverables—not ownership of AI models or source code.</li>
              <li>Product-specific details and limitations on each report page.</li>
            </ul></section>
          } @else if (pageKey === 'resources') {
            <section><h2>Resources and insights</h2><ul>
              <li>Explore information about forecasts, commodities and market intelligence.</li>
              <li>Use report descriptions to understand scope, format and coverage.</li>
              <li>Consider analytical outputs alongside other relevant information.</li>
            </ul></section>
          } @else if (pageKey === 'resources/faqs') {
            <section><h2>What does TerraQuantAI offer?</h2><ul><li>Digital reports, forecasts and market intelligence described on each product page.</li></ul></section>
            <section><h2>Am I purchasing an AI model?</h2><ul><li>No. You receive the listed report or deliverable—not the underlying model, source code or infrastructure.</li></ul></section>
            <section><h2>Can I access reports for free?</h2><ul><li>Reports marked Free can be viewed and downloaded from their product pages. Other products may have a price.</li></ul></section>
            <section><h2>Are forecasts guaranteed?</h2><ul><li>No. Forecasts are estimates. Actual market conditions and outcomes may differ.</li></ul></section>
            <section><h2>Where can I find report details?</h2><ul><li>Open a product page to see its description, coverage period, format and availability.</li></ul></section>
          } @else if (pageKey === 'privacy') {
            <section><h2>Information we collect</h2><ul>
              <li>Account details such as name and email address.</li><li>Order, payment and report-access records when applicable.</li>
              <li>Technical information needed to operate and secure the platform.</li>
            </ul></section>
            <section><h2>How information is used</h2><ul>
              <li>Create and manage accounts.</li><li>Provide report access and process transactions.</li>
              <li>Send essential account and service messages.</li><li>Maintain security, prevent misuse and improve the service.</li>
            </ul></section>
            <section><h2>Service providers</h2><ul><li>Hosting, database, email, payment and file-storage providers may process information needed to deliver their services.</li></ul></section>
            <section><h2>Retention and security</h2><ul>
              <li>Information is retained as needed for service, legal and security purposes.</li>
              <li>Reasonable safeguards are used, but no online system can be guaranteed completely secure.</li>
            </ul></section>
            <section><h2>Your choices</h2><ul><li>Depending on applicable law, you may request access, correction or deletion of personal information.</li></ul></section>
          } @else if (pageKey === 'terms') {
            <section><h2>Using the platform</h2><ul>
              <li>Use TerraQuantAI lawfully and provide accurate account information.</li>
              <li>Keep your login credentials secure and report suspected unauthorized access.</li>
            </ul></section>
            <section><h2>Reports and access</h2><ul>
              <li>Product pages describe each report, its scope, format and availability.</li>
              <li>Reports marked Free may be accessed without payment; paid products require the displayed payment process.</li>
              <li>Access is subject to the product's availability and these terms.</li>
            </ul></section>
            <section><h2>Permitted use</h2><ul>
              <li>Reports are for your own personal or internal business reference.</li>
              <li>Do not resell, redistribute or publicly publish reports without written permission.</li>
              <li>A report download does not transfer ownership of the platform, models or source code.</li>
            </ul></section>
            <section><h2>Platform availability</h2><ul><li>Features and reports may change or become unavailable. Continuous access is not guaranteed.</li></ul></section>
            <section><h2>Liability and legal rights</h2><ul>
              <li>Reports are informational and are not trading or investment instructions.</li>
              <li>To the extent permitted by law, TerraQuantAI is not responsible for losses arising from decisions made using report content.</li>
              <li>Nothing here limits rights or liabilities that cannot legally be excluded.</li>
            </ul></section>
          } @else if (pageKey === 'refund-policy') {
            <section><h2>Free reports</h2><ul><li>No payment is collected for reports explicitly marked Free.</li></ul></section>
            <section><h2>Paid digital products</h2><ul>
              <li>Check the report description, coverage, format and price before payment.</li>
              <li>If a payment is duplicated, a confirmed report cannot be accessed, or a delivered file is damaged, contact the company through its published contact channel.</li>
            </ul></section>
            <section><h2>Refund requests</h2><ul>
              <li>Requests are assessed using available order and payment details.</li>
              <li>Refunds or remedies required by applicable law will be provided in accordance with that law.</li>
              <li>Approved refunds may take additional time to appear, depending on the payment provider and bank.</li>
            </ul></section>
          } @else if (pageKey === 'disclaimer') {
            <section><h2>Informational use only</h2><ul>
              <li>Reports, forecasts and analytical outputs are provided for general information.</li>
              <li>They are not financial, investment, trading, legal, tax or other professional advice.</li>
            </ul></section>
            <section><h2>Not intended for trading</h2><ul>
              <li>Reports are generated for informational and analytical purposes—not for executing or directing trades.</li>
              <li>Do not treat forecasts, scenarios or estimates as buy/sell signals or guaranteed outcomes.</li>
              <li>Make independent decisions and seek qualified advice where appropriate.</li>
            </ul></section>
            <section><h2>Market risk and responsibility</h2><ul>
              <li>Markets are uncertain. Actual prices and conditions may differ from report estimates.</li>
              <li>Any trading, investment or business decision is made at your own risk.</li>
              <li>To the extent permitted by applicable law, TerraQuantAI is not liable for losses arising from decisions or trades made using or relying on report content.</li>
            </ul></section>
            <section><h2>Data and forecast limitations</h2><ul>
              <li>Outputs depend on available data, assumptions and methodologies.</li>
              <li>Information may be incomplete, delayed, revised or inaccurate.</li>
              <li>No guarantee is made as to accuracy, completeness or suitability for a particular purpose.</li>
            </ul></section>
            <section><h2>Third-party information</h2><ul><li>Some information may come from external sources that TerraQuantAI does not control or independently verify.</li></ul></section>
          } @else {
            <section><h2>Information</h2><ul><li>This page is being prepared. Return to the home page to explore available reports.</li></ul></section>
          }
          <p class="border-t border-brand-100 pt-4 text-xs text-ink-500">Last updated: 8 December 2026. These general policy summaries should be reviewed for the company's actual practices and applicable law.</p>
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
