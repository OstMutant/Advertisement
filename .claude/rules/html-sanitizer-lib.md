---
paths: ["html-sanitizer-lib/**"]
---

## html-sanitizer-lib

Plain Java library, no Spring Boot autoconfiguration, no domain knowledge — mirrors `query-lib`'s shape.
It is the one shared sanitizer of rich-text input for the starters; what its methods do is their comments.

---

## Admission criterion

A utility belongs in this module only when (a) genuinely needed by ≥2 starters, not "might be
useful later", and (b) it doesn't fit `platform-commons` specifically because of an
external-dependency concern `platform-commons`'s own governance rule would reject — not merely
"avoids duplication" as a standalone reason. This module starts with exactly one class; do not
pre-populate it speculatively.
