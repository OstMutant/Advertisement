---
paths: ["**/*.java"]
---

# No type branching: behaviour lives in the variants

A consumer never branches on a runtime type, neither with `instanceof` nor with a `switch` over a
sealed or polymorphic type. Behaviour that differs per variant is a method of the variant itself, so
a new variant is written in one place and no consumer changes.

The one exception is rendering: the module that draws a value may hold a single exhaustive `switch`
(no `default`) for it, so that a new variant fails the build there. Presentation never moves into
the shared kernel to avoid that switch.

Code that differs only in a type is generic, never a cast.
