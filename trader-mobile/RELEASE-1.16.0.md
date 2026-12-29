# Mitra Abadi Trader 1.16.0

- Isolated AI analysis on its own worker thread so slow provider responses do not block dashboard polling.
- Isolated MT5 command acknowledgement polling so a pending command does not delay live account/status refreshes.
- Made API request counting thread-safe across dashboard and AI workers.
- Added separate AI request latency reporting.
- Preserved the existing VPS/EA risk gates, spread guard, and order confirmation flow.

This release does not change the production Cloudflare Worker or VPS EA configuration. Real orders are not used for build verification.
