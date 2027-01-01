---
description: Run the `plan-approval-reviewer` agent on the plan shown last in the chat and show its findings with the corrected plan. Never writes code.
metadata:
  good_for: 'Findings, the agent''s work table with its spot-check and a corrected plan before the plan is approved.'
  not_good_for: 'Reviewing code; use `/deep-review`. A run can take tens of minutes even for a small plan.'
---

# /review-plan

Reviews the plan shown last in the chat. The flow (who asks, what the agent receives, the single
closing question) is the "Plan review on request" section of `.claude/rules/plan-approval.md`.

## Steps

1. Take the owner's request and the plan exactly as last shown in the chat; if no plan was shown,
   say so and stop.
2. Dispatch `plan-approval-reviewer` with the request and the plan only, never the author's
   conclusions about it. The owner's request is the approval of the dispatch.
3. Show the agent's `Work done` table and the spot-check as the "Plan review on request" section of `.claude/rules/plan-approval.md` defines. A mandatory check reported as not done, or whose evidence does not check out, is run by sending the agent back before the corrected plan is shown. Then show each of the agent's findings under the item it concerns or in the "Whole plan" list, fix the plan by them, show a rejected finding with its reason, then show the corrected plan and ask one question: whether the owner approves it.
4. Execute nothing before that answer.
