# `.claude/agents/worker/`

The worker every Haiku dispatch uses: it runs on `haiku` without the project's `CLAUDE.md` files in its context, so the
caller's prompt carries everything the task needs.

## Flow

Entry point: [`haiku-worker`](haiku-worker.md), dispatched directly —

```
Agent({description: "<short task description>", subagent_type: "haiku-worker", prompt: "<self-contained task>"})
```
