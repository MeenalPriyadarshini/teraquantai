# Staging setup runbook

This runbook describes the staged rollout. Keep Razorpay in **Test Mode** until the full checkout and delivery flow has passed. Do not expose the R2 bucket publicly.

## Stage A — code review and local validation

1. Review the pull request before merging.
2. Run backend tests/build from `backend` with `gradle test bootJar` (the repository currently uses the installed Gradle command and does not include a Gradle wrapper).
3. Run frontend checks from `frontend` with `npm ci` and `npm run build`.
4. Keep local storage as `FILE_STORAGE_PROVIDER=local`; no local secrets need to change.

## Stage B — Cloudflare R2 credentials

The bucket should remain private. No folder is required; the application writes UUID object keys.

Create an R2 API token scoped only to the `terraquantai-reports-prod` bucket with object read and write permissions (and delete permission because product deletion cleans up stored versions). Do not use account-wide admin credentials.

Add these values to the Render backend environment. Never commit or paste the secret values into GitHub:
- `FILE_STORAGE_PROVIDER=r2`
- `R2_ENDPOINT=https://<ACCOUNT_ID>.r2.cloudflarestorage.com`
- `R2_BUCKET=terraquantai-reports-prod`
- `R2_REGION=auto`
- `R2_ACCESS_KEY_ID` (R2 token access key)
- `R2_SECRET_ACCESS_KEY` (R2 token secret)

Keep `FILE_STORAGE_PATH` unchanged; it is ignored while the R2 provider is selected. Do not enable public bucket access or `r2.dev`.

Before enabling R2 on the live Render service, verify the code release and create a test product upload, then download it through an authenticated paid test order.

## Stage C — Razorpay Test Mode webhook

In the Razorpay **Test Mode** dashboard, create a webhook pointing to:

`https://teraquantai.onrender.com/api/v1/payments/razorpay/webhook`

Subscribe to `qr_code.credited` and `qr_code.closed`. Use the webhook secret generated in that dashboard and set it as Render's `RAZORPAY_WEBHOOK_SECRET`. This webhook secret is separate from the Razorpay API key secret. Keep both private.

The app verifies the webhook HMAC and event ID, checks the QR attempt, INR currency, captured payment status, and exact amount before marking an order paid. Auto-expiry is handled by the application's expiry timestamp; Razorpay documents that QR auto-expiry does not itself emit the `qr_code.closed` webhook.

## Stage D — frontend on Cloudflare Workers

The frontend uses Angular SSR. Cloudflare's current Angular Workers guide supports automatic Wrangler configuration. From the `frontend` directory, after pulling the reviewed branch and installing dependencies, run:

```powershell
npx wrangler --version
npx wrangler setup --dry-run
```

Review the proposed configuration before applying it. Do not run `wrangler deploy` yet. The automatic setup may update `angular.json`, `package.json`, `.gitignore`, and create `wrangler.jsonc`; review and commit those generated changes first. Cloudflare's current guide is linked in the project deployment notes.

Deploy the Worker to its temporary `workers.dev` hostname first. Test navigation, refresh/deep links, login, cookies, CSRF, and API calls. Only after these pass should the custom domain and DNS be connected.

## Stage E — payment and report-delivery acceptance tests

Use Razorpay Test Mode and test accounts only:
- Order total at or below ₹40,000 can proceed.
- Order total above ₹40,000 is rejected server-side.
- An order snapshots the report version that was purchased.
- Unpaid orders cannot download.
- A different customer's account cannot download another customer's report.
- A paid order can download the purchased version from private R2.
- Replayed webhook event IDs do not double-process.
- Wrong signature, wrong currency, wrong amount, unknown QR, and uncaptured payment do not mark an order paid.
- QR close/expiry permits the customer to create a fresh QR without losing the order.

Do not test with real money. Do not switch to Razorpay Live Mode until all checks, webhook delivery, and report download are verified and the owner explicitly approves.

## Current implementation notes

The backend supports local storage by default and an R2 S3-compatible provider when explicitly selected. Admin upload hashing is performed on uploaded bytes so it works with either provider. Orders retain the selected product version, and paid-order downloads are authorized by owner, order status, and order item. The 40,000 INR maximum is enforced by the order endpoint and the QR creation endpoint.

This is a staged implementation guide, not a statement that the deployment or end-to-end acceptance tests have already passed.
