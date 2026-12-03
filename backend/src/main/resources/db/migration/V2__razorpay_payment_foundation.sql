-- Razorpay QR payment attempts and idempotent webhook processing.
ALTER TABLE customer_orders
    DROP CONSTRAINT IF EXISTS customer_orders_status_check;

ALTER TABLE customer_orders
    ADD CONSTRAINT customer_orders_status_check
    CHECK (status IN ('PENDING_PAYMENT','PAYMENT_UNDER_REVIEW','PAID','REJECTED','CANCELLED','FAILED','EXPIRED','REFUNDED'));

CREATE TABLE payment_attempts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL REFERENCES customer_orders(id),
    provider VARCHAR(30) NOT NULL DEFAULT 'RAZORPAY',
    provider_qr_code_id VARCHAR(80) UNIQUE,
    provider_payment_id VARCHAR(80) UNIQUE,
    status VARCHAR(20) NOT NULL DEFAULT 'CREATING'
      CHECK (status IN ('CREATING','ACTIVE','PAID','FAILED','EXPIRED','CLOSED')),
    amount_paise BIGINT NOT NULL CHECK (amount_paise > 0),
    currency CHAR(3) NOT NULL DEFAULT 'INR' CHECK (currency = 'INR'),
    qr_image_url TEXT,
    qr_short_url TEXT,
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_payment_attempts_order_created
    ON payment_attempts(order_id, created_at DESC);

CREATE TABLE payment_webhook_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    provider_event_id VARCHAR(100) NOT NULL UNIQUE,
    event_type VARCHAR(100) NOT NULL,
    payload JSONB NOT NULL,
    processed_at TIMESTAMPTZ,
    received_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_payment_webhook_events_unprocessed
    ON payment_webhook_events(received_at) WHERE processed_at IS NULL;
