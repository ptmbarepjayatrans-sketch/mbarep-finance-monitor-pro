# Mitra Abadi Trader 1.3.0 — build candidate

## Changes
- Adds a deterministic on-device technical-analysis engine for all nine publisher timeframes: M1, M5, M15, M30, H1, H4, D1, W1 and MN1.
- Calculates EMA20, EMA50, RSI14, ATR14 and short-term momentum from validated OHLC bars.
- Adds a live multi-timeframe confluence panel that distinguishes bullish, bearish and mixed conditions.
- Rejects insufficient or invalid OHLC input instead of inventing a result.
- Keeps Cloudflare Workers AI as the separate server-side market commentary service.
- Keeps order execution and all risk checks under the existing MT5 EA/VPS controls; the local analysis panel cannot send orders.

## Validation
- Adds unit tests for insufficient candles, rising structure, falling structure and invalid OHLC.
- CI runs unit tests before building the release APK.

## Important
- Analysis is descriptive and is not a promise of market direction or profit.
- APK size is determined by real code, assets and dependencies. No dummy payloads are added just to inflate file size.
- This candidate must pass CI and device installation testing before being called production-ready.
