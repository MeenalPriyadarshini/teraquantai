import { Component, OnDestroy, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { DatePipe } from '@angular/common';
import { interval, Subscription, switchMap, takeWhile } from 'rxjs';
import { CartService } from '../../core/services/cart.service';
import { OrderService, RazorpayQrResponse } from '../../core/services/order.service';
import { InrPipe } from '../../shared/pipes/inr.pipe';
import { CustomerOrder } from '../../shared/models/order.models';
import { apiErrorMessage } from '../../shared/utils/api-error';

@Component({
  selector: 'app-checkout',
  imports: [RouterLink, InrPipe, DatePipe],
  template: `
    <section class="container-page py-12">
      <a routerLink="/cart" class="text-sm font-semibold text-brand-700 hover:underline">← Back to cart</a>
      <h1 class="mt-3 text-3xl font-extrabold text-ink-900">Checkout</h1>
      <p class="mt-2 text-sm text-ink-500">Review your order before creating a secure payment request.</p>
      @if (error()) { <p role="alert" class="mt-5 rounded-xl bg-red-50 p-4 text-sm text-red-700">{{ error() }}</p> }
      @if (!createdOrder()) {
        <div class="mt-8 grid gap-6 lg:grid-cols-[1fr_340px]">
          <div class="card p-6">
            <h2 class="text-lg font-bold text-ink-900">Your reports</h2>
            @for (item of cart.items(); track item.productId) {
              <div class="flex justify-between gap-4 border-b border-brand-100 py-4 text-sm"><span class="font-medium text-ink-800">{{ item.title }}</span><span class="font-semibold text-ink-900">{{ item.pricePaise | inr }}</span></div>
            }
            @if (!cart.items().length) { <p class="py-5 text-sm text-ink-500">Your cart is empty.</p><a routerLink="/solutions" class="btn-outline mt-3">Browse reports</a> }
          </div>
          <aside class="card h-fit p-6">
            <h2 class="font-bold text-ink-900">Order total</h2>
            <p class="mt-3 text-2xl font-extrabold text-ink-900">{{ cart.total() | inr }}</p>
            @if (cart.total() === null) {
              <p class="mt-3 rounded-xl bg-amber-50 p-3 text-sm text-amber-900">A report has no selling price yet. Ask the administrator to set its price before checkout.</p>
            } @else {
              <p class="mt-2 text-xs text-ink-500">The server recalculates the final amount from published product prices.</p>
              <button type="button" (click)="createOrder()" [disabled]="!cart.items().length || creating()" class="btn-primary mt-6 w-full justify-center disabled:opacity-50">{{ creating() ? 'Creating order…' : 'Continue to payment' }}</button>
            }
          </aside>
        </div>
      } @else {
        <div class="card mt-8 max-w-2xl p-6">
          <p class="text-sm font-semibold text-brand-700">Order created</p>
          <h2 class="mt-2 text-xl font-bold text-ink-900">Order {{ createdOrder()?.orderNumber }}</h2>
          <div class="mt-5 rounded-xl bg-brand-50 p-4">
            <p class="text-sm text-ink-600">Amount to pay</p>
            <p class="mt-1 text-2xl font-extrabold text-ink-900">{{ createdOrder()?.totalPaise | inr }}</p>
          </div>
          @if (createdOrder()?.status === 'PAID') {
            <p role="status" class="mt-5 rounded-xl bg-green-50 p-4 text-sm font-semibold text-green-800">Payment confirmed. Your purchased reports are now available in My Orders.</p>
            <a routerLink="/account/orders" class="btn-primary mt-4 inline-flex">View my orders</a>
          } @else if (qr()) {
            <div class="mt-6 text-center">
              <h3 class="font-bold text-ink-900">Scan to pay with UPI</h3>
              <p class="mt-1 text-sm text-ink-600">Single-use QR · Exact amount · Expires {{ qr()!.expiresAt | date:'shortTime' }}</p>
              @if (qr()!.imageUrl) {
                <img [src]="qr()!.imageUrl" alt="Razorpay UPI payment QR code" class="mx-auto mt-4 h-64 w-64 rounded-xl border border-brand-100 object-contain" />
              } @else {
                <a [href]="qr()!.shortUrl" target="_blank" rel="noopener" class="mt-4 inline-flex btn-outline">Open payment QR</a>
              }
              <p class="mt-4 text-sm text-ink-600">Keep this page open. We are checking payment status automatically.</p>
              <p class="mt-2 text-xs text-ink-500">Test Mode QR codes cannot be paid using real UPI apps. We'll use a simulated webhook to test confirmation.</p>
            </div>
          } @else if (qrLoading()) {
            <p class="mt-5 text-sm text-ink-600">Creating your secure Razorpay QR code…</p>
          } @else {
            <button type="button" (click)="generateQr()" class="btn-primary mt-5 w-full justify-center">Generate payment QR</button>
          }
          @if (paymentState() === 'EXPIRED') {
            <p role="status" class="mt-5 rounded-xl bg-amber-50 p-4 text-sm text-amber-900">This QR has expired. You can request a fresh payment QR below.</p>
            <button type="button" (click)="generateQr()" [disabled]="qrLoading()" class="btn-outline mt-3 w-full justify-center">Generate a new QR</button>
          }
          @if (paymentState() === 'PAID') {
            <p role="status" class="mt-5 rounded-xl bg-green-50 p-4 text-sm text-green-800">Payment received and verified successfully.</p>
            <a routerLink="/account/orders" class="btn-primary mt-3 inline-flex">Go to My Orders</a>
          }
          @if (paymentState() === 'FAILED') {
            <p role="status" class="mt-5 rounded-xl bg-red-50 p-4 text-sm text-red-700">Payment could not be confirmed. Please generate a new QR or contact support.</p>
            <button type="button" (click)="generateQr()" [disabled]="qrLoading()" class="btn-outline mt-3 w-full justify-center">Try another QR</button>
          }
        </div>
      }
    </section>
  `,
})
export class Checkout implements OnDestroy {
  protected readonly cart = inject(CartService);
  private readonly orders = inject(OrderService);
  protected readonly creating = signal(false);
  protected readonly qrLoading = signal(false);
  protected readonly error = signal('');
  protected readonly createdOrder = signal<CustomerOrder | null>(null);
  protected readonly qr = signal<RazorpayQrResponse | null>(null);
  protected readonly paymentState = signal('');
  private pollSubscription?: Subscription;

  ngOnDestroy(): void { this.pollSubscription?.unsubscribe(); }

  protected createOrder(): void {
    if (!this.cart.items().length || this.cart.total() === null || this.creating()) return;
    this.creating.set(true); this.error.set('');
    this.orders.createOrder(this.cart.items()).subscribe({
      next: (order) => { this.createdOrder.set(order); this.creating.set(false); this.generateQr(); },
      error: (err: unknown) => { this.creating.set(false); this.error.set(apiErrorMessage(err, 'We could not create your order. Please try again.')); },
    });
  }

  protected generateQr(): void {
    const order = this.createdOrder();
    if (!order || this.qrLoading()) return;
    this.qrLoading.set(true); this.error.set(''); this.paymentState.set('');
    this.orders.createRazorpayQr(order.id).subscribe({
      next: (response) => {
        this.qr.set(response); this.qrLoading.set(false); this.startPolling(order.id);
      },
      error: (err: unknown) => {
        this.qrLoading.set(false);
        this.error.set(apiErrorMessage(err, 'We could not create a Razorpay QR code. Check Test Mode API credentials and try again.'));
      },
    });
  }

  private startPolling(orderId: string): void {
    this.pollSubscription?.unsubscribe();
    this.pollSubscription = interval(4000).pipe(
      switchMap(() => this.orders.getRazorpayStatus(orderId)),
      takeWhile((result) => result.orderStatus !== 'PAID' && result.payment?.status !== 'EXPIRED' && result.payment?.status !== 'FAILED', true),
    ).subscribe({
      next: (result) => {
        if (result.orderStatus === 'PAID') {
          this.paymentState.set('PAID');
          this.createdOrder.update((order) => order ? { ...order, status: 'PAID' } : order);
          this.cart.clear();
          this.pollSubscription?.unsubscribe();
        } else if (result.payment?.status === 'EXPIRED' || result.payment?.status === 'FAILED') {
          this.paymentState.set(result.payment.status);
          this.pollSubscription?.unsubscribe();
        }
      },
      error: () => { /* A transient status request failure is retried on the next interval. */ },
    });
  }
}
