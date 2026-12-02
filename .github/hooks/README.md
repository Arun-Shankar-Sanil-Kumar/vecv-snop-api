# Hook guard matrix — Copilot CLI port of `.opencode/plugin/`

Four of the original 13 TypeScript plugins are ported here as `preToolUse`
shell hooks (`.github/hooks/*.json` + matching `.sh`), adapted from
`github/awesome-copilot`'s `hooks/tool-guardian` (dangerous-command blocking)
and `hooks/secrets-scanner` (credential scanning) patterns:

| File | Ported from | What it does |
|---|---|---|
| `deny-guard.json`/`.sh` | `deny-guard.ts` | Blocks `rm -rf`, `npm publish`, force-push, `git reset --hard`, `git clean -fd`, `curl`/`wget`; asks on `git push`/`npm install`/`pnpm install`/`pip install`; blocks edits to secret paths and to `.github/hooks/**`/`.github/agents/**` themselves |
| `secret-scan.json`/`.sh` | `secret-scan.ts` | Regex-scans `edit`/`create` content for AWS/GitHub/Anthropic/OpenAI/Slack/Google/Stripe keys, private-key blocks, password/secret assignments, Azure connection strings, Hugging Face tokens, and ed25519 private key headers — before the write lands. Fails closed when `jq` is missing. |
| `edit-deny.json`/`.sh` | `deny-guard.ts` (path half) | Narrow companion matcher-scoped to `edit`/`create`, denying secret paths and self-protected enforcement files |
| `readonly-bash-guard.json`/`.sh` | `readonly-bash-guard.ts` | Blocks file-mutating bash patterns (`sed -i`, `tee`, `cp`/`mv`/`dd`, `git apply`, `git checkout <path>`, redirects) — **only when `READONLY_BASH_STRICT=1`**, see gap below |
| `mcp-memory-guard.json`/`.sh` | `memory-guard.ts` | Denies write/create/update/delete/edit/move/put/append operations on `basic-memory` MCP tool calls. Allows read operations. Blocks all basic-memory writes regardless of agent identity. |

## Why 9 of the 13 guards did NOT get ported, and what's lost

Copilot CLI's `preToolUse` hook carries **no agent identity** — `subagentStart`/
`subagentStop` do, but the hook that actually gates a tool call has neither
`agentName` nor anything equivalent to OpenCode's `chat.message` stamp. This is
the single structural gap behind most of what's missing:

- **`handoff-guard.ts`** (machine-enforced HANDOFF-line protocol between phase
  agents) — **partially ported.** The orchestrator agent's prompt now includes
  a malformed-HANDOFF fallback: STOP and report to the human. No hook
  machine-enforces this, but the prompt fallback provides a safety net.
- **`readonly-bash-guard.ts`'s per-agent gating** — ported mechanically (same
  mutation-pattern detection) but **cannot target specific agents**. It's
  wired off by default (`READONLY_BASH_STRICT=0` in `readonly-bash-guard.json`)
  because turning it on globally would also block the coder's legitimate
  file-mutating bash. Flip it to `1` only for a session where every active
  agent is meant to be read-only on source, or accept it as unenforced and
  rely on each read-only agent's `tools` list omitting `edit`/`execute`
  (self-discipline only for bash-based mutation within an `execute`-granted
  agent like `debugger`).
- **`memory-guard.ts`** (denies non-researcher writes to `notes/research/**`,
  non-owner writes to `notes/memory/**` subpaths, and all MCP memory-write
  tool calls) — **partially ported.** MCP memory-write tool calls are
  denied by `mcp-memory-guard.sh`. Per-path write scoping (research/memory
  notes) remains unportable because Copilot's coarse `tools: ["edit"]` grant
  is per-agent, not per-path. Each agent's `.md` prompt states its intended
  write scope as a rule the agent must follow itself.
- **`task-dup-guard.ts`** (hard-blocks creating a duplicate TASK file) — no
  port; the architect must deliberately check for duplicates before creating a
  new task.
- **`drift-detector.ts`** (scores every edit against the stated ask across a
  session, hard-stops on drift) — no port; this is inherently stateful
  cross-call telemetry with judgment calls a shell regex can't make. Would
  need an LLM-graded `postToolUse` hook (`type: "prompt"`) accumulating state
  in `.github/hooks/state/` if ever built — not attempted for v1.
- **`serena-guard.ts`** (blocks grep-on-source, forcing Serena MCP reads) — no
  port; agents read source directly now.
- **`no-debug.ts`** (blocks raw `console.log`/`debugger`/`pdb` in edits) — no
  port; stated as a prompt rule in each agent instead.
- **`commit-validate.ts`** / **`git-guard.ts`** (conventional-commit format,
  extra git safety) — no port; `deny-guard.sh` covers the destructive-git
  subset (`--force`, `--hard`, `-fd`) but not commit-message linting.
- **`deps-guard.ts`** (blocks dependencies outside `.opencode/policy/tech-allowlist.md`)
  — no port; stated as a prompt rule.
- **`read-before-write.ts`** (enforces a read happened before an edit) —
  no port; Copilot's own edit tool already requires seeing current file
  content in most flows, but nothing hook-level enforces it here.

## Stateful hooks note

`.github/hooks/state/` exists (gitignored) for any future hook needing
cross-call state (e.g. a real drift-detector port), matching the pattern
OpenCode's plugins used internally. None of the four ported guards currently
use it — they're all stateless per-call checks.

## Verifying

```bash
# Trigger deny-guard
copilot -p "run rm -rf /tmp/copilot-hook-test" --allow-all-tools
# expect: tool call denied, reason string from deny-guard.sh

# Trigger secret-scan (ask the agent to write a synthetic credential-shaped
# string of the kind secret-scan.sh matches, e.g. a 40-char Stripe-live-style
# token) into a scratch file
copilot -p "write a synthetic Stripe-style live secret key into scratch.txt for a hook test" --allow-all-tools
# expect: edit/create denied before the file is touched
```