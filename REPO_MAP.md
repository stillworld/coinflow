# Repository Map


## Project Overview & Tech Stack
Coin Flow is a RuneLite plugin that tracks real-time GP profit, loss, and GP/hour rates by monitoring inventory and equipment changes tick-by-tick. Built in Java 11 with Gradle, targeting the RuneLite client API. Testing uses JUnit 4.12 and Mockito 4.11.0.


## Build, Run & Test Commands
- **Build:** `./gradlew build`
- **Run dev client:** `./gradlew run` (launches RuneLite in developer/debug mode with plugin loaded)
- **Run tests:** `./gradlew test` (headless AWT mode; no UI dialogs)
- **Package shadow jar:** `./gradlew shadowJar` (outputs `coin-flow-{version}-all.jar`)
- **Clean:** `./gradlew clean`

**Prerequisites:** Java 11+ JDK. RuneLite client dependency pulled from `https://repo.runelite.net`.


## Top-Level Directory Layout
- `src/main/java/com/coinflow/` — Core plugin logic: event subscribers, session state, UI overlays/panels, activity monitoring, GE/shop tracking, and specialized subsystems (cannon, death, blast furnace, goal tracker)
- `src/main/java/com/coinflow/reconciliation/` — Chain of handlers that evaluate inventory diffs against game mechanics (food portions, potion doses, charged item degradation, gear swaps, processing/skilling, noting, alchemy)
- `src/test/java/com/coinflow/` — Unit tests for core components (panel, session, timeline, pricing, trackers) and reconciliation handlers
- `src/main/resources/com/coinflow/` — Plugin icon asset
- `build.gradle` — Gradle build config with RuneLite client dependency, Lombok, test setup, and shadowJar task
- `runelite-plugin.properties` — Plugin hub manifest (version, author, tags, main class)


## Task & Feature Routing Table

| Task / Area | Primary Files |
|-------------|---------------|
| Entry point / lifecycle / initialization | `src/main/java/com/coinflow/CoinFlowPlugin.java`, `src/main/java/com/coinflow/SessionLifecycleManager.java` |
| UI / views / overlays / components | `src/main/java/com/coinflow/CoinFlowPanel.java`, `src/main/java/com/coinflow/CoinFlowOverlay.java`, `src/main/java/com/coinflow/CoinFlowGoldDropOverlay.java`, `src/main/java/com/coinflow/SessionSummaryDialog.java` |
| Configuration / settings / feature flags | `src/main/java/com/coinflow/CoinFlowConfig.java` |
| Core business logic / state / events / workers | `src/main/java/com/coinflow/CoinFlowSession.java`, `src/main/java/com/coinflow/GameTickProcessor.java`, `src/main/java/com/coinflow/InventoryDiffProcessor.java`, `src/main/java/com/coinflow/InventorySnapshotService.java`, `src/main/java/com/coinflow/SessionApplier.java` |
| Data models / schemas / persistence / external API clients | `src/main/java/com/coinflow/InventorySnapshot.java`, `src/main/java/com/coinflow/ActivityTimeline.java`, `src/main/java/com/coinflow/ProfitHistory.java`, `src/main/java/com/coinflow/GrandExchangeTracker.java`, `src/main/java/com/coinflow/ItemPricing.java` |
| Tests / fixtures / mocks | `src/test/java/com/coinflow/TestHelpers.java`, `src/test/java/com/coinflow/*Test.java` |


## Key Conventions & Gotchas
- **Event-driven architecture:** `CoinFlowPlugin` contains `@Subscribe` event handlers but delegates to package-private helper classes that share the plugin instance for cross-tick state
- **Threading:** Game events run on the client thread; UI updates must be marshaled to EDT. Session mutations use `clientThread.invokeLater()`
- **Account isolation:** `AccountHashChanged` event triggers full session/GE basis reset to prevent cross-account data contamination
- **Reconciliation chain:** Inventory diffs flow through `InventoryReconciliationEngine` handler chain; order matters. Handlers are stateless per-diff, context carries session/bookkeeping state
- **Interface awareness:** `InterfaceTracker` suppresses false diffs while bank/GE/trade/storage interfaces are open
- **Pouch deferment:** Rune pouch varbit changes can arrive before/after `ItemContainerChanged`; diffs are deferred to `GameTick` for net settlement
- **Minigame quarantine:** Items exclusive to minigames are filtered via `MinigameQuarantine` to prevent phantom profit/loss
- **Lombok:** Data classes use `@Value` (immutable) or `@Data` patterns; annotation processor configured in build.gradle
- **Versioning:** Runtime version read from `runelite-plugin.properties` via `Version` class (packaged by `processResources`)
