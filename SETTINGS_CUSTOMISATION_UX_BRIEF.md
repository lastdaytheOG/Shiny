# Shiny Settings & Customisation UX Brief

## Goal

Redesign Settings and Customisation so they feel deliberately crafted, premium, and unmistakably Shiny. The current screens work, but their repeated oversized cards and generic controls make them feel assembled from templates. The redesign should feel calm and considered, with motion that makes each option easier and more satisfying to use.

Keep every existing feature and setting. This brief is for improving the experience around them, not adding product scope.

## Live audit context

The visual audit was performed on the installed Shiny 1.3.0 build on a realme RMX5108 running Android 16, at 1080×2400 and system font scale 1.0.

### What currently feels generic

- Settings categories use nearly identical oversized dark cards, circular icon plates, and large labels. They all have equal visual weight, so the page feels like a list of templates rather than a clear settings system.
- Customisation stacks a search field, a horizontal category strip, a large preview card, and a slider. These elements don’t yet read as one composed editing experience.
- The Cover rounding preview is abstract and disconnected from the real app. The shown value is `45px`, but the live view did not make the slider thumb easy to see or show how the change affects the app as a whole.
- The category strip shows a clipped “Player style” label without a clear indication that the row can be swiped.
- Generic or inconsistent labels, such as “customize it”, weaken the sense of a finished product.
- Some settings and player controls animate with different amounts of bounce and scale, so taps feel like they come from different interfaces.

### What should feel better

- Settings should be compact, scannable, and clearly grouped. Use hierarchy, spacing, type, and restrained separators to distinguish sections; avoid making every row a large rounded card.
- Customisation should feel like a focused preview studio. Show the actual player or screen affected by the selected option, keep its controls close to that preview, and update the preview immediately as the user explores choices.
- Make every control’s state obvious: pressed, selected, disabled, saving, complete, or failed. Show a slider thumb and current value clearly.
- Give each screen one strong idea. Use Shiny’s dark foundation and Rose accent with restraint; artwork may add color inside relevant previews. Keep the music and the user’s choice in focus.

## Motion and performance findings

The Liquid UI has no call sites for the shared `AppMotion` tokens. Thirty-four Liquid UI files use press animations or glass-press effects, with press scales ranging from `0.8` to `0.985`. The glass press release uses a spring damping ratio of `0.42`; settings switches use `0.72`, sliders use `0.7`, and player controls use several different values. The app’s Instant/reduced-motion behavior is not consistent across all press effects.

Short Android frame-timing samples ran while the phone was actively set to 60 Hz (16.7 ms frame budget). Settings navigation missed 10 of 98 frame deadlines (10.2%), with a 53 ms 95th-percentile frame time. For context, other short samples showed 7 of 64 misses while opening Now Playing (10.9%), 10 of 141 during player mode changes (7.1%), and 5 of 181 on Discover choices (2.8%). GPU 95th-percentile time in the settings sample was 12 ms. These short runs are diagnostic signals, not a statistically complete benchmark; content loading and device scheduling may affect them. Android denied screen recording, so no continuous frame trace was captured.

Settled Home and Settings idle samples did not show ongoing redraws. Preserve that behavior: avoid decorative animation that keeps running while the user is reading settings.

### Motion direction

- Use one shared motion language across rows, cards, switches, sliders, choice strips, menus, and player controls.
- Keep press feedback small and immediate. Avoid extreme shrinking and spring-back bounce, especially on small icon buttons.
- Let selection indicators glide to the chosen option and update the preview in sync. Keep sliders attached to the finger; animate only the thumb’s emphasis at drag start and end.
- Reserve larger transitions for meaningful moments, such as opening the player or changing its mode. Keep routine setting changes quick and quiet.
- Use haptics selectively for meaningful selection or completion, not every tap.
- Ensure the app’s Instant/reduced-motion preference suppresses nonessential motion consistently across every control.
- Profile the settings navigation and preview transitions on device. Preserve a stable idle screen and good 60 Hz frame pacing; keep 120 Hz headroom in mind.

## Scope and guardrails

- Preserve all current settings, options, routes, preference keys, defaults, persistence, and side effects.
- Do not remove, rename, combine, or reinterpret an option. Do not add new settings or features.
- Keep changes limited to Settings and Customisation UI and their interaction feedback. Change shared components only when needed for consistency, and confirm that other screens retain their current behavior.
- No bloatware: no extra panels without a clear job, duplicate cards, decorative badges, filler text, feature tours, or extra controls.
- Avoid AI-looking patterns: random gradients, generic glowing blobs, excessive glass, arbitrary animation, ornamental labels, and repeated large-card layouts.
- Do not add dependencies. Do not add explanatory comments or boilerplate that do not help maintain the implementation.
- Respect accessibility, touch targets, readable contrast, dynamic text, and reduced motion.

## Acceptance criteria

1. The Settings landing page has a clear hierarchy and is easy to scan without every category looking like the same oversized tile.
2. Customisation presents a convincing live preview of the actual UI affected by the option.
3. Every option remains reachable and retains its existing behavior and saved value semantics.
4. The slider’s thumb, current value, and effect are clear; option strips communicate their swipe behavior without cutting off labels awkwardly.
5. Press, selection, toggle, and preview animations feel like one family and respect reduced motion.
6. No content clips at the app’s 360 dp width; check the target phone and a smaller layout.
7. No idle animation causes continuous redraws on static settings pages.
8. Report the files changed, interactions visually checked, and any remaining performance limitations.

## Agent prompt

```text
Act as a principal product designer and senior Android Compose engineer. Redesign and implement the Shiny Settings and Customisation experience using the brief above.

Before editing, inspect the existing Settings and Customisation routes, shared controls, and preference wiring. Map every current option to its route, stored value, default, and behavior so the redesign preserves functionality exactly. Use your judgment to make the design cohesive; do not stop for approval on routine design decisions.

Create a quiet, premium, human-crafted interface with clear hierarchy and purposeful spacing. Make Customisation preview-led: show the real UI being changed, place the related control beside it, and make selection feedback immediate and clear. Use the existing Shiny visual identity with restraint.

Make motion feel consistent on every option and button: immediate restrained press feedback, clear selected states, smooth but controlled transitions, and previews that respond in sync. Avoid exaggerated bounce, giant press shrink, arbitrary decorative motion, and animation while a settings page is idle. Make Instant/reduced-motion behavior consistent.

Preserve every feature, option, route, preference key, default, and side effect. Do not add or remove functionality, add dependencies, or expand scope beyond Settings and Customisation plus any shared control changes required to support them. Keep source free of unnecessary comments and the UI free of filler copy.

Avoid bloatware and AI-looking work: no generic oversized card wall, random gradients, glowing blobs, excessive glass, repeated decorative layers, unnecessary badges, explanatory paragraphs, or visual effects without a functional purpose. Do not copy another music app wholesale. Make the result feel intentional and specific to Shiny.

After implementation, manually inspect the relevant screens and interactions on the connected Android phone, including scrolling, selected/pressed states, preview updates, reduced motion, and a narrow layout. Do not toggle or overwrite unrelated user preferences during verification. Report what changed, what you checked, and any remaining issues. Do not add or run tests unless requested.
```
