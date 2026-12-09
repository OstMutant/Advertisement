# counter-spring-boot-starter

The home of the database store of the counters behind the limits of the application.

## What it provides

- `config/CounterAutoConfiguration` — the auto-configuration of the module; it registers no beans.

## Dependencies

- `platform-commons` — the module's only project dependency; no Maven dependency on any sibling starter, enforced by this module's own `maven-enforcer-plugin` rule.
