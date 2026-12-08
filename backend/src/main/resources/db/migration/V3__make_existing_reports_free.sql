-- The current catalogue is being offered as a free-report trial.
-- Preserve report files, versions, categories and publication status; only reset prices.
UPDATE products
SET price_paise = 0,
    currency = 'INR',
    updated_at = now()
WHERE price_paise IS DISTINCT FROM 0;
