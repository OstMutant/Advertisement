---
description: Creates a complete new UI domain in `marketplace-app` following the established patterns.
metadata:
  good_for: 'Scaffolding the whole View, Overlay, handlers and query set in one pass.'
  not_good_for: 'Domains that do not follow the Advertisement and User reference classes, which it copies from.'
---

Create a complete new UI domain called $ARGUMENTS in marketplace-app following the established patterns.

## Reference implementations

`.claude/rules/marketplace-app.md`, section "Reference Implementations".

## Package structure

```
ui/views/main/tabs/$ARGUMENTS_LOWER/
├── $NAMEView.java
├── $NAMEOverlay.java
├── card/ or grid/
│   └── $NAMECardView.java or $NAMEGridConfigurator.java
├── overlay/
│   ├── modes/
│   │   ├── $NAMEViewOverlayModeHandler.java
│   │   └── $NAMEFormOverlayModeHandler.java
│   └── elements/
└── query/
    ├── $NAMEQueryBlock.java
    ├── $NAMEFilterMeta.java
    ├── $NAMESortMeta.java
    └── $NAMEQueryConfig.java
```

## Rules per class

**$NAMEView:**
- `extends VerticalLayout`, `@SpringComponent @UIScope @RequiredArgsConstructor @Slf4j`
- `init()` — `protected`, order and loading: the "View Pattern" section of `.claude/rules/marketplace-app.md`
- `refresh()` — `private`, always with try/catch/finally { queryStatusBar.update() }
- `@PreDestroy destroy()` — only if settingsPaginationBinding is present

**$NAMEOverlay:**
- `extends AbstractEntityOverlay`, holds `private OverlaySession session`
- `switchTo()` — first line: `currentFormHandler = null`
- `openForView` / `openForEdit` / `openForCreate` → `launchSession(this::switchTo)`
- `switchToEdit` → `session = session.toEdit(); switchTo()` (never `launchSession`)
- `proceed()` runs after a successful save: EDIT puts the saved entity into the session, CREATE calls `closeToList()`
- `afterDiscard()` goes back to View or calls `closeToList()`; `doCancel()` of the base class calls `discardChanges()` before it

**$NAMEViewOverlayModeHandler:**
- `extends AbstractViewOverlayModeHandler`, implements `Configurable<T, Parameters>`
- Implements: `buildPrimaryContent()`, `buildHeaderActions()`

**$NAMEFormOverlayModeHandler:**
- `extends AbstractFormOverlayModeHandler`, implements `Configurable<T, Parameters>`
- `activate()` delegates to `buildBinder(dto)` for binder logic
- `layout.setContent(...)` unconditionally (no tabs); history/restore is a header-action icon
  button (`.$NAME-history-button`) opening the shared `EntityActivityOverlay` — see
  `.claude/rules/marketplace-app.md` "Form Handler Pattern" / "Breadcrumb Pattern"
- Public `discardChanges()` for form reset

**$NAMEQueryBlock:**
- `@UIScope`, `initLayout()` — private `@PostConstruct`
- Registration: `sortProcessor.register(SortMeta.FIELD, icon, actionBlock)`
- Registration: `filterProcessor.register(FilterMeta.FIELD, field, actionBlock)`

**$NAMEFilterMeta / $NAMESortMeta:**
- `@NoArgsConstructor(access = AccessLevel.PRIVATE)`
- `SortFieldMeta.of(EntityDto.Fields.fieldName, I18nKey)` — always Fields.*, never raw strings

**$NAMEQueryConfig:**
- `@Bean @UIScope FilterProcessor<FilterDto>`
- `@Bean("${name}SortProcessor") @UIScope SortProcessor` with CustomSort
- `@Bean @Scope("prototype") QueryStatusBar<FilterDto>`

## Domain access

The UI never injects a `*Port` (`ArchitectureRulesTest`): the view, overlay and handlers call a
service of `marketplace-orchestrator`, which composes the ports; a new use case adds its service
there (`.claude/rules/marketplace-orchestrator.md`).

## After generation

1. Register new view in MainView tabs
2. Add i18n keys to `I18nKey` enum
3. Add translations to `messages_en.properties` and `messages_uk.properties`
4. Verify compilation: `bash scripts/build-and-test.sh --no-unit --no-integration`
