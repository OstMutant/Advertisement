#!/usr/bin/env python3
# ── Header ──────────────────────────────────────────────────────────────────
# Description: The real duration of one Dagu node, from the times Dagu's REST API reports for it (with or
#   without a fraction of a second), shared by the run monitor and the run report.
# Usage: imported by scripts/ci/dagu-rest-run-monitor.py and scripts/ci/dagu/pipeline-metrics.py, never run
#   on its own.
# Uses: python3 (stdlib only -- datetime, re).
# Env: None.
# Input: None.
# Outputs: defines step_duration_seconds.
# Returns: nothing on import.
# ────────────────────────────────────────────────────────────────────────────
import re
from datetime import datetime


#######################################
# Real duration of one Dagu node.
# Arguments:
#   node - one node of a DAG run as Dagu's REST API returns it.
# Outputs: None.
# Returns: whole seconds from startedAt to finishedAt (never negative), or None when either is unset or unreadable.
#######################################
def step_duration_seconds(node):
    try:
        started, finished = (
            datetime.fromisoformat(re.sub(r"(\.\d{6})\d+", r"\1", node[key]).replace("Z", "+00:00"))
            for key in ("startedAt", "finishedAt")
        )
    except (KeyError, ValueError, TypeError):
        return None
    return max(0, int((finished - started).total_seconds()))
