---
paths: ["marketplace-app/**"]
---

## marketplace-app: UI Layer

The main Vaadin application. All UI code lives here — no UI in starters.

Java package root: `org.ost.marketplace`

---

## UI Component Patterns

### Configurable prototype beans

Vaadin UI components that require runtime data use the `Configurable<T, P>` pattern:

```java
@SpringComponent
@Scope("prototype")
public class MyPanel extends Div
        implements Configurable<MyPanel, MyPanel.Parameters>, Initialization<MyPanel> {

    // Parameters: Java record for ≤4 simple fields; Lombok @Builder for 5+ or any callback
    @Value @lombok.Builder
    public static class Parameters {
        @NonNull Long entityId;
        Runnable onSave;
        Runnable onCancel;
    }

    @Override @PostConstruct
    public MyPanel init() {
        // structural setup only: CSS classes, layout skeleton — no data, no service calls
        addClassName("my-panel");
        return this;
    }

    @Override
    public MyPanel configure(Parameters p) {
        // data loading, button wiring, value binding — called once per use
        return this;
    }
}
```

Instantiation via `UiComponentFactory<MyPanel, MyPanel.Parameters>` (declared as a bean in `ComponentFactoryConfig`):
```java
componentFactory.build(MyPanel.Parameters.builder().entityId(id).onSave(onSave).build());
```

**Rules:**
- `init()` — structural setup only. No data, no service calls.
- `configure()` — data + behavior. Called once after `init()`.
- `Parameters` as Java record when ≤4 simple fields: `new MyPanel.Parameters(id, name)`.
- `Parameters` with Lombok `@Builder` when 5+ fields or any `Runnable`/`Consumer` callback.
- `Configurable` lives in `org.ost.marketplace.ui.core`.
- `Initialization` lives in `org.ost.marketplace.ui.core`.
- `UiComponentFactory<T extends Configurable<T, P>, P>` (marketplace-app `ui.core`) extends `ComponentFactory<T>` (platform-commons); `build(P params)` calls `get().configure(params)` directly, no cast.
- Use `UiComponentFactory<T, P>` for Configurable prototype UI beans (those that implement `Configurable` and need `.build(params)`), with `P` matching the bean's own `Parameters` type (e.g. `UiComponentFactory<MyPanel, MyPanel.Parameters>`).
- Use `ComponentFactory<T>` for an optional bean, one that exists only with its starter; never for a domain `*Port` — the UI calls `marketplace-orchestrator`.

**When NOT to use Configurable:**
- Component has distinct modes with different UI structure → use explicit named methods:
  `configureForView(Long id)`, `configureForEdit(Long id)`, `configureForCreate(String sessionId)`.
- Component needs only 1–2 simple setters → plain setters, no `Parameters`.
- Do NOT use positional-argument methods with 4+ parameters in any module — use `Parameters` instead.

---

## Overlay Pattern

### OverlaySession — immutable state machine
Every overlay uses a private `record OverlaySession` holding its `mode`, the domain DTO being shown, the save/close callbacks and an `enteredFromView` flag; the exact fields differ per overlay (see `AdvertisementOverlay`).
Mode transitions return new instances — never mutate fields directly:
```java
session = session.toEdit();          // correct
session = session.toView();          // correct
session = session.withEntity(fresh); // correct — after save
session.mode = Mode.EDIT;            // wrong — record, mutation is impossible
```

### switchTo() — the only way to transition between modes
Always call `switchTo()` to transition between overlay modes. Never call `launchSession()`
for transitions — `launchSession()` resets the entire layout and triggers an unnecessary
JS scroll-reset. `launchSession()` is only for the initial overlay open.

```java
// correct — transitioning between modes
session = session.toEdit();
switchTo();

// wrong — resets layout
session = session.toEdit();
launchSession(this::switchTo);
```

### currentFormHandler — reset before switchTo()
At the start of `switchTo()` always reset `currentFormHandler = null` before the switch expression.
Without this, after VIEW→EDIT→VIEW the handler remains non-null and `hasUnsavedChanges()`
returns `true` even though the form is already closed.

```java
@Override
protected void switchTo() {
    currentFormHandler = null;  // always the first line
    OverlayModeHandler handler = switch (session.mode()) { ... };
    ...
}
```

### proceed() — update entity in session
After a successful save `handleSave()` of `AbstractEntityOverlay` calls `afterSave(true)` and then `proceed()`.
In EDIT mode `proceed()` always updates the entity in the session via `withEntity()`:
```java
if (session.mode() == Mode.EDIT) {
    XxxDto fresh = currentFormHandler.getSavedXxxDto();   // e.g. getSavedInfoDto() in AdvertisementOverlay
    if (fresh != null) session = session.withEntity(fresh);
} else {
    closeToList();
}
```

### discardChanges() — the only name for resetting a form
The method for resetting form state in FormOverlayModeHandler is always named `discardChanges()`.
`doCancel()` of `AbstractEntityOverlay` calls it before `afterDiscard()`; an overlay that leaves a form any other way, such as a section switch, calls it first:
```java
if (currentFormHandler != null) currentFormHandler.discardChanges();
```

---

## View Pattern

### init() — structure and visibility
The `@PostConstruct init()` method in all View classes is always `protected`, never `public`.
The order inside init() is fixed:

```java
@PostConstruct
protected void init() {
    // 1. CSS class and sizing
    // 2. Build main component (grid / container)
    // 3. Build contentWrapper
    // 4. add(contentWrapper, overlay)
    // 5. Subscriptions (queryBar, pagination, shortcuts)
    // 6. settingsPaginationBinding.register(...)
    // 7. refresh() — only in the view shown at start
}
```

A view behind a tab loads nothing in init(): the owner of the tabs calls its `refreshOnTabSelect()` on each selection of the tab.

Do not split init() into small `initXxx()` methods if each does 1–2 lines.
Extract into a separate method only when logic is complex (e.g. Grid column configuration
via a dedicated `*GridConfigurator` class).

### refresh() — always with try/catch
The `refresh()` method in all View classes is always `private` and always guarded:

```java
private void refresh() {
    try {
        // fetch + render logic
    } catch (ConstraintViolationException ex) {
        log.warn("Validation error: {}", ex.getMessage(), ex);
        notificationService.validationFailed(VALIDATION_FAILED_KEY, ex);
        clearContent();
        paginationBar.setTotalCount(0);
    } catch (Exception ex) {
        log.error("Failed to refresh view", ex);
        notificationService.failure(LOAD_ERROR_KEY, ex);
        clearContent();
        paginationBar.setTotalCount(0);
    } finally {
        queryStatusBar.update(); // if queryStatusBar is present in this view
    }
}
```

Never leave `refresh()` without try/catch — an unhandled exception means a blank screen for the user.

### Error messages — never an exception's own text
A user sees only translated text. A catch logs the exception and then calls
`NotificationService.failure(fallbackKey, ex)` (the reason of a known refusal, otherwise the fallback)
or `validationFailed(headingKey, ex)`; `error(key)` takes no arguments. A new refusal the user should
understand gets its case in `failure`.

### Refresh method name
The data refresh method in a View is always named `refresh()`, never `refreshGrid()`,
`refreshData()`, or any other variant.

---

## Query Layer Pattern

### FilterMeta and SortMeta — Fields.* constants only
In `*SortMeta` and `*FilterMeta` classes, fields always reference typed `Fields.*` constants
from the DTO, never raw strings:

```java
// correct — compiler catches renames
SortFieldMeta.of(AdvertisementInfoDto.Fields.updatedAt, ADVERTISEMENT_SORT_UPDATED_AT)

// wrong — silent failure on refactoring
SortFieldMeta.of("updatedAt", ADVERTISEMENT_SORT_UPDATED)
```

---

## Form Handler Pattern

### buildBinder() — separate method
Binder creation and field binding logic is always extracted into a separate `buildBinder(<Dto> dto)`
method, never inlined into `activate()`.

### History access — an icon button opening EntityActivityOverlay, not a tab
`AbstractFormOverlayModeHandler` has no tab machinery (see `.claude/nav/adr-index.md`).
`layout.setContent(...)` is called unconditionally;
history/restore is a header-action icon button (`.{domain}-history-button`) that opens the shared
`EntityActivityOverlay` (`ui/views/components/audit/`) stacked on top via `BaseOverlay.openNested()`:

```java
private UiIconButton buildHistoryButton() {
    UiIconButton historyBtn = new UiIconButton(getValue(USER_ACTIVITY_BUTTON), VaadinIcon.CLOCK.create());
    historyBtn.addClassName("user-history-button");
    historyBtn.addClickListener(_ -> entityActivityOverlay.openFor(EntityActivityOverlay.Parameters.builder()
            .entityRef(new EntityRef(EntityType.USER, params.getUser().id()))
            .parentSteps(params.getBreadcrumbSteps())
            .parentFormLabel(params.getUser().name())
            .currentLabelKey(USER_ACTIVITY_BUTTON)
            .onRestoreRequested(this::handleRestoreFromActivity)
            .build()));
    return historyBtn;
}
```

---

## Breadcrumb Pattern

### BreadcrumbStep — a growing stack, not a fixed back-link
`record BreadcrumbStep(String label, Runnable onClick)` (`ui/views/components/overlay/`) — `label`
is an already-resolved `String` (not an `I18nKey`), so it also fits dynamic labels (e.g.
the user name passed as `parentFormLabel` to `EntityActivityOverlay`). `AbstractEntityOverlay.buildBreadcrumbSteps()` returns the
list-tab step by default, plus a "View" step (`OVERLAY_BREADCRUMB_VIEW`) whenever
`isEditMode() && enteredFromView()` — never rewrite existing segments when navigating deeper, only
append. `OverlayLayout.setBreadcrumbLinks(List<Component>)` renders the chain with `›` separators
only *between* links. `EntityActivityOverlay.openFor(...)` extends the calling overlay's own
`buildBreadcrumbSteps()` (passed as `parentSteps`) with one more segment (`parentFormLabel`), so
the nested history overlay's breadcrumb reflects the real navigation path taken, not a fixed
2-segment pair. See `.claude/nav/adr-index.md` for the full history of this design.

---

## Reference Implementations

When adding a new domain, use these as reference:
- View: `AdvertisementsView` (init structure) + `UserView` (refresh guard)
- Overlay: `AdvertisementOverlay` (OverlaySession, proceed(), mode switching)
- ViewModeHandler: `AdvertisementViewOverlayModeHandler` (AbstractViewOverlayModeHandler)
- FormModeHandler: `AccountNameFormModeHandler` (buildBinder separate)
- QueryBlock: `AdvertisementQueryBlock` and `UserQueryBlock` (identical structure)
- FilterMeta: `AdvertisementFilterMeta` (Fields.* constants)
- SortMeta: `AdvertisementSortMeta` (Fields.* constants)

---

## I18n

`I18nService`, `InstantFormatter`, `LocaleProvider` live in `org.ost.marketplace.services.i18n`. Starters have no i18n infrastructure of their own — all UI i18n lives here.

Translation keys — single consolidated enum:
- `org.ost.marketplace.services.i18n.I18nKey` — all app keys (main app, audit, attachment). Has `forAction(ActionType)` static method.

**Rules:**
- Never use raw `MessageSource` directly in UI components — use `I18nService.get(I18nKey)`.
- Never build keys dynamically: `"changes.field." + fieldName` — use typed enum with explicit mapping. `AuditTimelineRowRenderer`'s `labelFor(EntityType, String rawFieldKey)` is the one place resolving a raw DTO field-name constant to its label — a `switch` on the already-compiler-checked `Fields.*` constant, not a dynamically-built key, so it already follows this rule rather than needing an exception.
- `I18nParams` interface: implement `getI18nService()` to get `getValue(I18nKey, ...)` as a default.

---

## Security: @PreAuthorize and Vaadin

`@EnableMethodSecurity` is active. **Never put `@PreAuthorize` at class level on service beans.** Vaadin initializes view beans on the first HTTP request before the user authenticates; a class-level annotation causes an `AuthorizationDeniedException` during view wiring, preventing any view from loading.

- Method-level `@PreAuthorize` is fine for REST controller endpoints.
- Services (e.g. `AuthService`) intentionally have no `@PreAuthorize`.
- Non-Vaadin REST controllers live in the sibling `marketplace-rest-api` module, not here — see
  `.claude/rules/marketplace-rest-api.md`. `GET /health` and `GET /sitemap.xml` (both routed from
  that module) still need their own explicit `permitAll()` rule in *this* module's own
  `SecurityConfig`, ahead of the catch-all (see next bullet), since Spring Security's URL-based
  rules are independent of which module physically contains the controller class.
- `SecurityConfig` uses `anyRequest().permitAll()` at the URL layer — deny-by-default does not
  apply to this app's single-route Vaadin SPA model (see `.claude/nav/adr-index.md`).
- Actuator endpoints have their own rules ahead of the catch-all: health, `/livez` and `/readyz` are
  public, Prometheus is public only on a separate management port, every other exposed endpoint needs
  `ADMIN`, so adding an endpoint to the exposure list never makes it public; an anonymous request to one of them
  gets 401, never a redirect to the sign-in page.
- The health component `drain` is out of service while the file of `marketplace.drain.marker-file`
  exists (empty by default); a readiness group that includes it lets a deployment move traffic away
  from an instance before stopping it.
- `InactiveAccountSessionFilter` ends a site session whose actor id no longer resolves to an active account, so a
  signed-in request always has a current user. It is created in `SecurityConfig`, never a bean. A site session is ended
  only through `AuthService.logout()`, because Vaadin installs its own security context holder strategy after the beans
  are built, so an object that captured the strategy earlier clears the wrong context.
- Login (the sign-in server's `/login` through `SubjectAuthenticationProvider`) goes through the orchestrator's
  `LoginAttemptLimiter`, which every entrance that checks a password uses: the attempt is counted before the
  password check and a success clears the count. Registration (`UserPort.register()` → `UserService.register()`)
  counts only real failures. A success never stays counted (see `.claude/nav/adr-index.md`).
- `application-prod.yml` sets `server.forward-headers-strategy: native`: Tomcat takes the client
  address and the scheme from the `X-Forwarded-*` headers of an internal address only, so rate limits
  see the real client and an HTTPS request gets a `Secure` session cookie. A proxy with a public
  address needs `server.tomcat.remoteip.internal-proxies`, and the `Forwarded` header is not read
  (see `.claude/nav/adr-index.md`).

---

## Naming Conventions

### Class suffixes
- `*Service` — stateless business logic. Lives in `services/` or `ui/views/services/` (UI-layer services).
- `*Panel` — Spring bean that assembles a Vaadin UI subtree (returns `Div`/component). Lives in `ui/views/components/`.
- `*Util` — static-only utility class (`@NoArgsConstructor(access = PRIVATE)`). Lives in `ui/views/utils/`.
- `*Binding` — prototype bean that manages a lifecycle (register/unregister listeners). Lives next to the service it supports (e.g. `ui/views/services/pagination/`).
- `*Overlay` — full-screen Vaadin overlay (extends `AbstractEntityOverlay` or `BaseOverlay`).
- `*Config` — Spring `@Configuration` class. Infrastructure-level configs live in `config/`. Feature-scoped factory configs stay next to the components they configure.

→ SPI interface naming (`*Port`, `*Hook`): `.claude/rules/platform-commons.md`

### Package structure
- `config/` — app-level Spring configuration (`config/db/`, `config/ui/`, `config/seo/`, `config/health/`, `config/auth/` — the sign-in server's login chain `AuthServerLoginConfig` (with the `localeResolver` bean of its pages, and the registration of `InactiveAccountServerSessionFilter`, which forgets the server's session of an account that is no longer active before the authorization and consent addresses are served), `SiteLoginProperties`, `SiteClientRegistrationConfig` (the site as an OIDC client) and `SiteAuthorizationRequestResolver` (copies `ui_locales` and a validated `continue` into the sign-in request and returns the person to it) — for sub-domains)
- `services/auth/` — authentication (`AuthService` — logout, `SiteOidcUserService`/`ActorOidcUser` — the site's OIDC principal whose name is the local actor id, `SubjectAuthenticationProvider` — the password check that signs a person in under the stable subject for the sign-in server, `AuthContextService` — current-user context, read by the actor id the authentication names; `CurrentUserMemo` — its per-request memo)
- `services/i18n/` — `I18nKey` enum, `I18nService`, `I18nServiceImpl`, `LocaleProvider`, `InstantFormatter`
- `services/security/` — `AccessEvaluator` (delegates role/ownership checks to `marketplace-orchestrator`'s `AuthorizationService` — see `.claude/rules/marketplace-orchestrator.md`)
- `spi/` — thin, dedicated forwarders over a UI-shell resource, implementing the `UiLabelHook`/`SessionActorHook` SPIs that `marketplace-orchestrator`'s own `AuditDomainHookImpl`/`CurrentActorHookImpl`/`ActivityEnrichHookImpl` call through — see `.claude/rules/marketplace-orchestrator.md`'s "Forwarder SPI pattern" for the full table. `UiLabelHookImpl` wraps `I18nService` (`translateActorDeletedSuffix`, `labelFor(AdKind)`, `noMediaPlaceholder()` — one interface, since all three wrap the same resource); `SessionActorHookImpl` wraps `AuthContextService`. `CurrentUserMemo` (`services/auth/`) implements `CurrentUserChangeHook`. Three more forwarder SPIs are implemented directly by an existing class in its own natural package instead of a dedicated `spi/` wrapper, since each already owns the wrapped resource: `UiLocaleHookImpl` (`ui/views/services/`) implements `UiLocaleHook` over the UI-scoped `LocaleProvider`; `SettingsPaginationService` (`ui/views/services/pagination/`) implements `SettingsChangeHook`; `AuthContextService` (`services/auth/`) implements `CurrentUserHook` against `SecurityContextHolder`. `AuditActivityEnrichHook`'s implementation, `ActivityEnrichHookImpl`, lives in `marketplace-orchestrator` — see `.claude/rules/marketplace-orchestrator.md`.
- `ui/core/` — `Configurable<T,P>`, `Initialization<T>`, `UiComponentFactory<T, P>`, `PaginationDefaults`
- `ui/auth/` — the pages of the sign-in server: `AuthPagesController` (GET `/login` and `/oauth2/consent`, rendered from the Thymeleaf templates under `templates/auth/` and the `static/auth-assets/` styles with the `auth.*` message keys), `AuthPageLocaleResolver`, `AuthPageFailureHandler`, `RefusedSignInViewResolver` (the page for a sign-in request the server cannot send back to its client), `ConditionalOnSignInPages` (the switch of these pages); the header button and the sign-up dialog reach the sign-in through `ui/views/main/header/SiteSignInUrl`
- `ui/dto/` — `Identifiable` and other shared UI DTOs
- `ui/mappers/` — UI-form ↔ DTO mappers (`AdvertisementMapper`, `UserMapper`, `*FilterMapper`)
- `ui/query/` — query-bar infrastructure (`QueryBlock`, `QueryStatusBar`, `filter/`, `sort/`, `elements/`, `utils/`)
- `ui/views/components/` — reusable Vaadin UI components (incl. `audit/`, `attachment/`, `fields/` subpackages). `fields/` contains `QuillEditor` (rich-text web component wrapping Quill v2) and standard field wrappers.
- `ui/views/utils/` — pure static utilities only (`*Util` classes)
- `ui/views/services/` — UI-layer Spring services; `*Binding` beans live in the same subpackage as the service they support

All modules use `config` (not `configuration`) for Spring configuration packages.
