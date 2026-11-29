---
trigger: always_on
---

# Git & Project Workflow Rules

## Git CLI Conventions
- Prefer `git switch` / `git switch -c` and `git restore` over `git checkout` in commands and user-facing guidance.
- On Windows PowerShell, avoid trailing-slash globs in `git add` (e.g. `dir/prefix-*/`) because PowerShell does not expand them before invoking `git`; pass explicit directory paths instead.

## Branch, PR & Spec-Driven Workflow
- **PR-first:** Do feature/fix work on dedicated branches (`git switch -c <type>/<slug>`), open PRs referencing the issue (`Closes #<num>`), and merge via squash after `Android Unit Tests` and `Website Build` CI checks pass.
- **Selective Spec-Kit SDD:** Reserve full Spec-Kit ceremony (`specify` → `plan` → `tasks` → `implement`) for `M`/`L` architectural features (e.g., Room+FTS database, `:core:designsystem` modularization, responsive multi-pane layouts). Use lightweight GitHub Issue → PR for `XS`/`S` bugs and chores.
