## [0.15.0](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.14.0...v0.15.0) (2026-12-29)

### Features

* preview any tolerance in the visual report ([b35539b](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/b35539b9e3d3921dc2b54f3040e436010f1c57cc))

## [0.14.0](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.13.2...v0.14.0) (2026-12-29)

### Features

* make the visual report easier to review and share ([a08c05a](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/a08c05a67895f6644e1529d561052e43e296824a))

## [0.13.2](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.13.1...v0.13.2) (2026-12-29)

### Bug Fixes

* keep clients that differ only in realmRef apart ([8c8aa50](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/8c8aa503943c76317144a5b996a422221e9293a3))

## [0.13.1](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.13.0...v0.13.1) (2026-12-28)

### Bug Fixes

* press the submit button of themes that give it no id or name ([ead0235](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/ead02357b204cf2a7c0ca4d00536f22d18e6939b))

## [0.13.0](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.12.0...v0.13.0) (2026-12-28)

### ⚠ BREAKING CHANGES

* BrowserSession.fill and click throw AssertionError, naming
the URL, instead of the engine's timeout exception. Code that catches a
RuntimeException from them has to catch AssertionError.

### Features

* run the OAuth client's browser methods in Playwright ([8d036fa](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/8d036fa6e3b9cd8ca8dfac90297611decb946e4d))
* sign in to themes that keep only the field names ([4b4c6c4](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/4b4c6c4dc1b05679e60a5ffe3eca5a0589b9dcd1))

### Bug Fixes

* give a Playwright install command that runs from a test-scoped dependency ([48ff7e5](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/48ff7e50f6fe218800e1c7fab09a441a8b78f6df))

## [0.12.0](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.11.0...v0.12.0) (2026-12-27)

### Features

* make providers that read the system clock follow ServerTime ([6ef8b4d](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/6ef8b4d99e02306e3b1d967dbafcf066fa00b2c1))
* support projects on JDK 17 and choose the server's JDK ([6de927e](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/6de927e385456d1ebdd0dfd7a3de21defa2f8d43))

### Bug Fixes

* select the adapter's admin client whatever the classpath order ([5b0f70f](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/5b0f70fe5b22d2192955522bc9744a7db4e9e4ec))

## [0.11.0](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.10.0...v0.11.0) (2026-12-25)

### Features

* control Keycloak's time and scheduled tasks with ServerTime ([809b243](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/809b24386d88af2f21271f15ce8377b2bcdd6c97))

### Bug Fixes

* apply SPI options on Keycloak before 26 in the Quarkus adapter ([574423c](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/574423cc445b6a8abf6607728e81d82585b9081e))

## [0.10.0](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.9.0...v0.10.0) (2026-12-17)

### Features

* **plugin:** let projects select another Keycloak patch version ([aac6c4c](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/aac6c4c79db271256f26146c46a7785f4244f1f7))

### Bug Fixes

* **runtime:** align the Keycloak 21.0 Quarkus bootstrap with Keycloak's own version ([7e79878](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/7e79878eb86f7235c8bafea461314b66bd77cf9e))

## [0.9.0](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.8.0...v0.9.0) (2026-12-16)

### Features

* **runtime:** support Keycloak 21.0.2 ([9fd20cf](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/9fd20cf9999b11f069b1eb4b441ce2918d2b3b54))
* **runtime:** support Keycloak 26.0.8 and 26.4.7 ([f816ffe](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/f816ffe63603f6396091f174644e3d21d6ab1559))
* **runtime:** update Keycloak to 19.0.3 and 26.8.3 ([8a58f27](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/8a58f272ee53539fb3f3258d0671b3119e1a6eb4))

## [0.8.0](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.7.0...v0.8.0) (2026-12-15)

### ⚠ BREAKING CHANGES

* **playwright:** InteractiveAuthenticationFlow.browser() returns a
BrowserSession instead of a ManagedWebDriver. Replace flow.browser()
with flow.browser().unwrap(ManagedWebDriver.class) where Selenium code
or the Framework's page objects need the driver, and driver() calls
with unwrap(WebDriver.class). OidcAuthorizationResult gains state,
error and errorDescription. @InjectSamlClient no longer starts a
Selenium browser by default and keycloak-test-framework-saml depends on
keycloak-test-framework-playwright; add browser = BrowserEngine.SELENIUM
to a test that logs in with Selenium.

### Features

* **admin:** send older Keycloak servers only the fields they know ([6c170fc](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/6c170fcce68ca43216c3dfa8b0803f07b9dfe5bb))
* **diagnostics:** keep the evidence of a failed test as a CI artifact ([7e66b46](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/7e66b4626e97567f6c702fec7b69d5a0f169aff3))
* **mail:** add an inbox API and snapshot support for mail flows ([28fefd9](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/28fefd9edc0adcd6c0919d9ba99021679f6896b5))
* **playwright:** add Playwright sessions and an engine-neutral browser session ([5fdb225](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/5fdb22594eadcd0be829a413a7bc2d4a6f4e8fa5))
* **providers:** deploy provider files on the Framework's embedded server ([549e89f](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/549e89fda0fe50af258024629292729611734fac))
* **quarkus:** include the server log's last lines when the process does not start ([bd0282b](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/bd0282b0b6ac7ed0784cf92de6541c6448faf691))
* **snapshot:** hold requests and scheduled tasks during a restore on the embedded server ([0834ec7](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/0834ec79b5ee51a226894da3ef40cfae3b8f7d23))
* **snapshot:** reset Keycloak state on the Framework's embedded server ([6580022](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/658002207bb447ee5bf5333c4810d0d01d3cc9d0))
* **visual:** add screenshot baselines for theme regression tests ([e71b00f](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/e71b00f53b5e3ec3613fc6b559fce7934e0eec92))

### Bug Fixes

* **undertow:** serve the embedded Keycloak 15 at localhost ([7b01365](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/7b013656119ffbc74a989ee2c3349abc60a77438))

## [0.7.0](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.6.0...v0.7.0) (2026-12-03)

### Features

* **runtime:** support Keycloak 19.0.2 ([e70d29a](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/e70d29affc1eac710d2d53309d37dcdfe0bf50c4))

## [0.6.0](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.5.2...v0.6.0) (2026-11-28)

### Features

* **providers:** deploy provider JARs, directories and EARs from disk ([df36319](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/df3631934331e204ea13b71aee583175075e8444))

## [0.5.2](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.5.1...v0.5.2) (2026-11-27)

### Bug Fixes

* **undertow:** let provider dependencies override built-in providers ([ea5e5fa](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/ea5e5fa96fde677274c2884b703c85224a51d66d))

## [0.5.1](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.5.0...v0.5.1) (2026-11-27)

### Bug Fixes

* **release:** publish the Undertow 15 adapter and runtime ([0eaa19b](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/0eaa19bc897e98caf2f144c75ae0ed691a8a0c4d))

## [0.5.0](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.4.0...v0.5.0) (2026-11-27)

### Features

* **ldap:** load custom schema and emulate memberOf ([ed73437](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/ed734371c131a5710cb1179cbcd7c40b2ebbdcbd))
* **proxy:** add a front proxy for reverse-proxy headers and client addresses ([307af4f](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/307af4f99e214c6cdcc6ee85fb95c4dc92e44647))
* **proxy:** terminate HTTPS and mutual TLS in the front proxy ([42abf35](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/42abf35c55a7fbacdebd45a78a6ca9d97f00daf9))
* **saml:** log in through existing realm clients and IdP-initiated SSO ([fffac8e](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/fffac8e66a2da1dbf2364b02b26a4544f9fd7183))
* **undertow:** pass spiOption settings to Keycloak 15 providers ([4419a36](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/4419a36dc88e2170c4f69664d152bcd12c453a56))

## [0.4.0](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.3.0...v0.4.0) (2026-11-24)

### Features

* **auth:** unify interactive browser flow API ([24ccf0b](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/24ccf0b1140869f359ae58027f7c03827d6b52e8))
* **bom:** manage extension versions and default suppliers ([6da7077](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/6da7077cbff3042e498e0fdc3016aeaf4dfda8c3))

## [0.3.0](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.2.0...v0.3.0) (2026-11-24)

### Features

* **snapshot:** add class-level state reset annotation ([87bf1fb](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/87bf1fb9c0f7ce202904b628428839db849b62f0))
* **snapshot:** unify snapshot API across runtimes ([b501916](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/b5019166f081c4e44bb9c1fea9ad1abdee3bc77e))

### Bug Fixes

* **snapshot:** reject global stateful resources ([9e4df9d](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/9e4df9dfc6cb2184e892bdd2833f8776f42784e1))

## [0.2.0](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.1.0...v0.2.0) (2026-11-24)

### ⚠ BREAKING CHANGES

* **runtime:** Keycloak 20–26 now use the official Quarkus bootstrap through the Quarkus extension and matching runtime artifacts. The runtime Maven plugin selects kc.test.runtime.version, and Keycloak 15.0.2 is removed from the default build and CI matrix.

### Features

* **extensions:** verify custom SPI loading across runtimes ([a98107a](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/a98107a4d8b93931fc48ebf7e43dd6c5859d0987))
* **runtime:** replace modern Undertow bootstrap with Quarkus ([2fc14d8](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/2fc14d8ee84de9a374d85c7e389b84344c5bfbda))

### Bug Fixes

* **ci:** prefetch JUnit platform launcher ([71418b1](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/71418b1854a2801d60a866c989aeaaf2b0597ca7))
* **ci:** prefetch JUnit platform provider ([ad69898](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/ad6989840be997873ad0390beef1b4c9a7add2b0))
* **quarkus:** stabilize integration test startup ([c898386](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/c8983862d03777e33697d192298dad3fe81c9cd8))

## [0.1.0](https://github.com/wadahiro/keycloak-test-framework-extensions/compare/v0.0.0...v0.1.0) (2026-11-21)

### ⚠ BREAKING CHANGES

* **api:** Artifacts now use groupId io.github.wadahiro.keycloak.testframework and Java packages under io.github.wadahiro.keycloak.testframework.*. Update dependency coordinates and imports.

### Features

* **broker:** add OIDC and SAML broker testing support ([63abe00](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/63abe0051ae73352b7f1d8b8b0beaf034a11ed13))
* **ldap:** add in-memory federation test support ([091249d](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/091249dfa4045dd177f36c22ddb38faf044276b2))
* **testing:** add isolated Keycloak integration testing ([4737570](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/4737570d332868ef7a436849ab5fbea7fce6f6d6))

### Bug Fixes

* **runtime:** restore legacy Keycloak integration tests ([76564ad](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/76564ad4b538bb8f36fa05fe8d305903cc6ed647))

### Code Refactoring

* **api:** align Maven and Java namespaces ([a3dd977](https://github.com/wadahiro/keycloak-test-framework-extensions/commit/a3dd977d81a985914a2e694e83c2180ef7885a0a))
