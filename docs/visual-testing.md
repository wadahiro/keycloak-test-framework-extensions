# Visual regression tests for themes

`keycloak-test-framework-visual` compares screenshots of Keycloak pages with baseline images kept in your test sources. Use it to catch unintended changes when you customise a login, account or email theme, or when you upgrade Keycloak. It builds on [`keycloak-test-framework-playwright`](playwright-testing.md), so it brings the same optional 230 MB Playwright dependency.

Setup, a complete test, the `Visual` and `VisualOptions` API, the message-key check, the update and mismatch modes and all settings are in [the visual testing reference](../skills/keycloak-test-framework-extensions/references/visual.md). This guide explains how the checks behave and how to run them in a team. For a minimal CSS-only theme, see `undertow-integration-tests/src/test/resources/vrt-theme`.

## How a check works

1. **The page is made repeatable.** Animations are disabled, the caret is hidden, one image pixel equals one CSS pixel, light colour scheme and reduced motion are emulated, and the check waits for web fonts and images. Navigation and waiting for the right content stay in your test.
2. **Masks are painted by the browser.** Elements you mask are filled with a solid colour before the screenshot, so personal or random data never reaches a baseline. A mask that matches nothing fails the check, because it would hide nothing.
3. **The capture must be stable.** The page is captured until two consecutive screenshots are identical (at most five); otherwise the check fails and says the page does not settle.
4. **The comparison is perceptual.** Colour distance is measured in YIQ space and pixels that differ only by anti-aliasing are not counted, which removes the main noise between two renderings (the same approach as Playwright's own screenshot assertions; the comparer is a Java implementation of the pixelmatch algorithm and adds no dependency). `pixelTolerance` (default 0.1) says how far one pixel may differ; `maxDifferentPercent` (default 0) says how many pixels may. A different image size always fails. The default tolerance is lenient for pale colours and thin text, and a change entirely below it passes; see [pixel tolerance](../skills/keycloak-test-framework-extensions/references/visual.md#pixel-tolerance).

## Baselines

A baseline is `<baseline dir>/<runtime>/<name>.png`, for example `src/test/resources/visual/keycloak-26/ja/login.png`.

- `<runtime>` is `keycloak-<major>` of the prepared Keycloak runtime (or `kctf.visual.runtime`), because the markup differs between major versions. Browsers other than Chromium get a `-<browser>` suffix.
- A name may contain `/` segments, so a parameterised test builds variants such as `ja/login` or `dark/login`.
- The baseline directory also holds `environment.properties` (sorted, no timestamp, so it only changes when the environment does) with the environment id, browser, version, OS and architecture the baselines were recorded with.

Baselines are never created silently: they are created or changed with `kctf.visual.update` on the reference environment, and a matching baseline is never rewritten, so an update run causes no file churn. Review the new images in the pull request like any other change.

## Failures

A failed check writes its images and an HTML report under `target/visual`; upload that directory from CI. The `AssertionError` lists the expected, actual and diff files, the baseline path, the capture size and the browser, and the update command. In the diff, differing pixels are red and forgiven anti-aliasing is yellow.

The report lists the checks to review, groups them by runtime failures first; within one status, variants such as `ja/login` and `dark/login` are next to each other. Each one can be compared side by side, by swipe, onion skin, blink or diff; boxes mark the changed regions, `J` and `K` jump between them, and a size change is stated with both sizes.

## Reference environment

Pixel comparison is only reliable where the rendering is identical, and font rendering differs between operating systems, and between Linux images, even for the same browser build. Choose **one** reference environment and record and compare baselines only there. Everything else is a non-reference machine.

**Recommended: the official Playwright Java container, pinned by tag and digest.** Use `mcr.microsoft.com/playwright/java:v<playwright.version>-noble@sha256:<digest>` as the CI job's container. The image carries the browsers, their system libraries, fonts, a JDK and Maven, and its tag must equal `playwright.version`. A plain runner image plus `playwright install --with-deps` is not immutable: the runner image is refreshed regularly and its font packages drift under the baselines. A project-specific image only pays off if you need extra fonts; build it `FROM` the pinned digest.

- **Fonts.** The digest is the font pin. For stability that does not depend on the machine at all, bundle web fonts (woff2) in your theme: glyph choice then no longer falls back to system fonts, which matters most for CJK text. Log `fc-match "sans:lang=ja"` and `fc-list | sort | sha256sum` in the job to see a font change.
- **Name the environment.** Set `kctf.visual.environment` (for example `playwright-java-1.65.2-noble-amd64`) in the reference job. It is stored in `environment.properties` next to the baselines, because `os.name` is just "Linux" and cannot tell the reference image from another Linux.
- **Developers do not record baselines locally.** They work with `kctf.visual.enabled=false`, or compare on their machine with `kctf.visual.environment.mismatch=compare` for a rough look, and download the `actual` images of a CI run. Reproducing the container on macOS is best effort: on Apple silicon the native arm64 image rasterises differently from CI's amd64, and `--platform linux/amd64` runs Chromium and the JVM under emulation, which is slow enough to make Keycloak start-up time out.

### When the environment differs

A run on another environment than the recorded one fails on CI and skips locally by default ([modes](../skills/keycloak-test-framework-extensions/references/visual.md#baselines)). It fails on CI because a Playwright upgrade would otherwise turn the build green with every check skipped. Self-hosted CI without a `CI` variable should set `kctf.visual.environment.mismatch=fail` explicitly. The report counts skipped checks when another check of the run needs review.

Updating is guarded too, so that baselines are not silently replaced with renderings from another machine. A browser-version change alone is allowed with `update=true`, which is the Playwright-upgrade path; the run warns that every baseline in the directory should be re-recorded together.

### Recording and reviewing baselines

Record on the reference environment only. In this repository a manually started workflow does it: *Actions, Record visual baselines, Run workflow* on the branch, with `missing` or `true`. It runs the visual checks in the pinned container and uploads `visual-baselines-keycloak-<major>` (the baseline tree) and `visual-report-keycloak-<major>` (`target/visual`). Download the artifacts, copy the baselines into the sources and commit them as `test(visual): re-record baselines for <reason>`. The workflow never commits or pushes. Review the new images in the pull request with GitHub's image diff (side by side, swipe, onion skin) and the report, which shows old and new image for every replaced baseline.

A Playwright upgrade moves the browser build, so do it in its own pull request: bump `playwright.version`, the image tag and the digest together (the workflow checks that tag and version agree), then re-record with `update=true`.

### Size and coverage

Keep baselines small: 1280x800 at scale factor 1, at most about 150 KB per image and about ten images per Keycloak major. A full re-record of this repository's sample theme is about 1 MB. Do not use Git LFS at this size; it adds friction for forks. Cover the Keycloak versions you actually deploy (this repository records 15 and 26); other runtimes can run with `kctf.visual.enabled=false` and still capture and check message keys. A minor Keycloak upgrade can change markup under the same `keycloak-<major>` directory, so expect a re-record in the same pull request.

### This repository

The integration tests run with `visual.enabled=false` in the ordinary test matrix: pages are captured, masks and message keys are checked, nothing is compared. The `visual` job in `ci.yml` runs the comparison in the pinned container for Keycloak 15 and 26. It is switched on by the repository variable `VISUAL_CHECKS=true`, to be set after the first baselines are committed. `VisualEngineIT` records its own temporary baselines to prove the pipeline on any machine.
