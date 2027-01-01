# `.claude/hooks/` — hook scripts of Claude Code

A Claude Code hook is a command the harness runs on an event of a session, such as the owner's message or a tool
call. This folder holds the hooks that are too large to stay inline in [`settings.json`](../settings.json), which
wires every hook to its event.

## Flow

Claude Code is the only caller. By hand, each hook takes the event as JSON on stdin:

```bash
python3 -I .claude/hooks/approval-reply.py < event.json
python3 -I .claude/hooks/bash-write-guard.py < event.json
```

The two hooks meet in one file per session, the approval marker: the reply hook writes it and the Bash hook reads
it, as does the inline gate of the `Write`, `Edit`, `NotebookEdit`, `Agent` and `Skill` calls. A hook script that
fails must not open the gate, so the wiring closes it or asks instead; while the Bash hook fails, its own denials
do not apply and its call asks the owner.

The Bash hook also reads the reading markers of a session in `/tmp/claude-nav-check/`, which the inline `Read` hook
of [`settings.json`](../settings.json) writes when a rule file is read.

```mermaid
flowchart TD
    R[owner's message] --> A[approval-reply.py]
    A --> C{clear yes?}
    C -->|yes| M[/marker created/]
    C -->|no| X[/marker removed/]
    T[Bash command] --> G[bash-write-guard.py]
    G --> D{writes into a<br/>marker folder?}
    D -->|yes| F[denied]
    D -->|no| B{raw docker build or run,<br/>or a Maven build goal?}
    B -->|yes| F
    B -->|no| S{project script before<br/>the rule files were read?}
    S -->|yes| F
    S -->|no| W{writes outside /tmp<br/>or runs a project script?}
    W -->|no| N[normal permission flow]
    W -->|yes| K{marker present?}
    M --> K
    X --> K
    K -->|yes| P[no question from this hook]
    K -->|no| Q[asks the owner]
```
