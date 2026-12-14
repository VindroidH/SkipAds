# SkipAds

React web rewrite of the SkipAds Android ad-skipping rule manager and accessibility matching simulator.

## Features

- **Rule Configuration (`Overview`)**: Import JSON rule files (`Select rule config`), load the bundled `AppRules/app_rules.json` preset, edit and validate raw JSON, export configurations, and toggle Accessibility Service authorization (`Auth a11y service`) with `localStorage` persistence.
- **Parsed Rule Table (`Rule Table`)**: Search and filter managed packages, inspect deterministic MD5 rule IDs, and add, append, or remove `default` / `custom` rules.
- **Service Simulator (`Simulator`)**: Test the ported `SkipAdsService` engine (`windowId` deduplication, `200ms × 15` retry polling, `click`, bounding-box gesture tap, and `GLOBAL_ACTION_BACK`) against simulated app windows with live execution logs.
- **Schema Reference (`Rule Schema`)**: Documentation for `package`, `rule`, `custom_rules`, `keyword`, `class`, and `action`.

## Running Locally

```bash
npm install
npm run dev
```
