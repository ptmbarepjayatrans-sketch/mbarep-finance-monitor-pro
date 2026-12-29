# Mitra Abadi Trader 1.2.0

- Native multi-timeframe OHLC candlestick chart fed by MT5 Publisher: M1, M5, M15, M30, H1, H4, D1, W1, MN1.
- Cloudflare Workers AI market-structure analysis with a cached summary refreshed by the VPS publisher every five minutes.
- Live positions and pending-order tables.
- App-observed API request count, latency, MT5 heartbeat and quote age.
- EA and Master Gate switches apply immediately after a tap; failed server changes revert the displayed switch.
- Dynamic spread threshold is ATR-aware and never exceeds the configured hard ceiling. The EA still blocks entries when actual spread is above that threshold.
- AI is decision support only; the EA's existing deterministic strategy and risk guards remain the execution authority.
