# KANTA Reborn Design System

**Status:** normative direction for new UI; existing Java screens remain supported and are migrated incrementally.

This document is the source of truth for the KANTA iOS 27 Glass / Liquid-Glass visual language on Android and iOS. Before changing UI, inspect this document and the existing primitives under `apps/android/app/src/main/java/ph/kanta/reborn/ui/components/`.

## Visual foundations

| Token | Target | Android source |
|---|---|---|
| Canvas | `#080E1A` | `@color/kanta_canvas` (current Android token is the established dark KANTA canvas) |
| Glass surface | `#111C33`, approximately 78–85% alpha | `KantaLiquidGlass` and `KantaTheme` |
| Hairline | `#1E2E4D`, 1dp | `@color/kanta_hairline` / theme border |
| Card radius | 20dp | design target; use the closest existing component token until migrated |
| Pill radius | 999dp | `@dimen/kanta_radius_full` |

Glass surfaces use layered translucent fills, a subtle top-edge specular catch, and a 1dp rim. Android 12+ may use `RenderEffect` blur where it is safe and measurable; API 26–30 must receive a legible solid/layered fallback. Never make blur a functional dependency.

The existing `KantaLiquidGlass` Java factory is the current implementation seam. New Kotlin code should compose existing wrappers rather than duplicate drawable recipes.

## Required primitives

- **Cards:** `KantaCard` or a reviewed glass-card wrapper; no raw `CardView` styling in new screens.
- **Icon badges:** 40dp × 40dp tinted squircle, 12dp radius, approximately 12% category tint.
- **Controls:** `KantaProgressBar`/`KantaSliderRow` for the established slider treatment: 6dp track, live right-aligned value badge, accessible content description.
- **Segments:** `KantaTabSelector`/`SegmentedPillBar` with a 999dp pill shape.
- **Status:** compact `StatusPill`-style treatment; do not turn status into a paragraph.
- **Explanation:** use a bottom sheet or `(i)` affordance for help longer than one line (when a suitable component exists); do not obstruct the primary task.

Prefer the existing `ui/components/` kit and `KantaLiquidGlass` over introducing another one-off widget. New reusable primitives belong in that package and require a focused test/contract.

## Forbidden patterns

New UI must not introduce:

- raw `SeekBar`, default framework `Button`, or unstyled `CardView`;
- rectangular outlined buttons, thick opaque borders, or arbitrary gradients;
- hardcoded hex colors in layouts or Kotlin/Java UI code; use resource/theme tokens;
- dense inline multi-sentence help walls where progressive disclosure is possible;
- invisible, zero-size, or decorative views inserted into weighted layout columns;
- a second queue, playback owner, audio lifecycle, or UI-side persistence authority.

Existing legacy widgets are not rewritten solely for conformance. When modifying a legacy screen, migrate the touched surface only if behavior and accessibility remain preserved.

## Architecture contract for new work

Use the repository's actual Java-first baseline while Kotlin is introduced:

1. **UI:** Activity/custom view code renders state and forwards typed user actions. It must not own audio, network, or durable file-I/O decisions.
2. **Presentation:** New Kotlin features should isolate immutable state and actions behind a presentation boundary. `ViewModel`/`StateFlow` is the preferred destination when that layer is introduced; do not add a fake ViewModel around a simple existing view.
3. **Domain:** Complex rules belong in platform-free Kotlin/Java core code where feasible. No Android view imports in domain logic.
4. **Data/engine:** repositories and the existing controller/native audio boundaries remain the single source of truth. TinySoundFont, microphone DSP, and local-server lifecycles must not be moved into UI classes.
5. **Flow:** state flows down; user intents flow up. Preserve generation fences, cancellation, idempotency, FIFO reservations, and lifecycle ownership.
6. **Dependency injection:** prefer constructor-injected interfaces at new boundaries. Do not introduce Hilt/Koin or a singleton rewrite without a separately reviewed migration plan.

## Verification

- Host/core regression tests remain mandatory for domain and audio behavior.
- `lintDebug` and the repository lint-contract tests remain mandatory for Android UI/resource changes.
- New Kotlin code must compile with Java 17 and preserve Java interoperability.
- Device/emulator visual acceptance is separate from compilation and CI claims.
- Screenshot/snapshot testing may be added later after choosing and pinning one supported framework; no unconfigured golden-baseline gate is implied by this document.

## Migration notes

The Android app currently has established Java components and no ViewModel/StateFlow layer. Kotlin-first means new files and touched new features use Kotlin; it does **not** require a wholesale Java rewrite. Existing token values are authoritative until a reviewed token migration updates all consumers together.
