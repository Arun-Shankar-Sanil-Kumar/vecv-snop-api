# Copilot CLI Instructions — Project Entry Point

> **Start here for Copilot CLI.** This file configures how Copilot CLI interacts with this project.

## Project Overview

Multi-agent coding platform with enforcement hooks. 9 agents collaborate via strict handoff protocol. No single agent has unrestricted access.

## Quick Start

1. **Review the tour**: `.github/tour.md` for project orientation
2. **Check context**: Basic Memory MCP for tech stack and project state
3. **Review agents**: `.github/agents/` for agent definitions
4. **Understand hooks**: `.github/hooks/` for enforcement rules

## Agent System

### 9 Specialized Agents
- **prompt-builder** — Intake: transforms raw user input into a context-enriched dispatch prompt
- **orchestrator** — Routes handoffs between agents
- **architect** — Plans work, writes backlog
- **coder** — Implements via TDD
- **debugger** — Bug investigation
- **researcher** — Shared wiki writer
- **reviewer** — Delivery review
- **reflector** — Regression notes
- **git-guardian** — Git operations & hygiene

### Handoff Protocol
Every agent's final message MUST end with:
```
HANDOFF: status=<STATUS> next=<AGENT> reason="<WHY>"
```

### Status Values
- BUILT, DONE, DONE-NEEDS-VERIFY, BLOCKED-BUG, BLOCKED-DESIGN
- ROOTCAUSE-READY, VERIFY-PASS, VERIFY-FAIL-MECH, VERIFY-FAIL-DESIGN
- STUCK, PASS, FAIL-MECH, FAIL-DESIGN, LOGGED

## Enforcement Hooks

### Deny Guard (`deny-guard.sh`)
- Blocks destructive commands (rm -rf, git push --force)
- Blocks edits to enforcement files
- Blocks secret file access
- Requires human confirmation for git push

### Edit Deny (`edit-deny.sh`)
- Blocks edits to .github/hooks/ and .github/agents/
- Blocks edits to .github/policy/

### Secret Scan (`secret-scan.sh`)
- Scans for hardcoded secrets
- Blocks common credential patterns

### Read-Only Bash Guard (`readonly-bash-guard.sh`)
- Restricts bash commands for read-only agents

### MCP Memory Guard (`mcp-memory-guard.sh`)
- Guards MCP server memory access

## Memory Bank

### MCP Storage
The project uses the `basic-memory` MCP server as the primary source of truth for persistent context.
- **Context & State**: Managed via MCP notes.
- **Search**: Use `mcp_basic_memory_search` for retrieval.
- **Activity**: Use `recent_activity` for session history.

### Evidence Trail
- **Location**: `.github/evidence/`
- **Naming**: `EVID-NNN-description.md`
- **Purpose**: Runtime observations, test results, debugging evidence

## Workflow

### State Machine
Defined in `.github/workflow/state-machine.yml`

### Task Templates
Defined in `.github/workflow/task-template.md`

### Task Location
Tasks are stored in `plan/` directory with `TASK-NNN-task-name.md` naming.

## Safety Rules

1. **No secrets** — Never hardcode credentials, API keys, or tokens
2. **No destructive commands** — git push --force, rm -rf, git reset --hard are blocked
3. **No edits to enforcement files** — .github/hooks/, .github/agents/, .github/policy/
4. **File size cap** — 200 lines per new file
5. **Conventional commits** — feat:, fix:, docs:, refactor:, test:, chore:

## Git Hygiene

### Commit Format
```
type(scope): description
```

### Allowed Types
- feat, fix, docs, refactor, test, build, ci, chore, perf, revert

### Branch Strategy
- No direct commits to main/master
- Create topic branches for work
- Get review approval before merging

## Model Placement

### Rung 1 (Highest)
- Architect
- Complex reasoning for architecture decisions

### Rung 2 (One Up)
- Debugger
- Strong debugging capabilities

### Rung 3 (Base)
- All other agents
- Efficient execution

## MCP Servers

Configured in `.github/mcp.json` (or `.vscode/mcp.json`):
- **qartez** — Repository analysis, search, and refactoring
- **serena** — Precision editing and LSP diagnostics
- **basic-memory** — Memory storage
- **searxng** — Web search
- **github** — GitHub repository and issue management
- **puppeteer** — Headless browser for web automation and testing

## Documentation

### Key Files
- `.github/tour.md` — Newcomer orientation
- `.github/guides/platform-overview.md` — Platform setup
- `.github/guides/troubleshooting.md` — Recovery procedures
- `.github/workflow/README.md` — Workflow explanation

### Memory Bank
- `.github/INDEX.md` — Master index of all governance files
- **Basic Memory MCP** — Persistent context across sessions
- `.github/evidence/` — Runtime evidence trail

## Usage

### Start a Task
```
@prompt-builder implement user authentication
```

### Ask for Help
```
@debugger investigate test failure in auth module
```

### Get Information
```
@researcher document the API endpoints
```

## Troubleshooting

See `.github/guides/troubleshooting.md` for:
- Hook execution issues
- Handoff protocol problems
- Memory bank persistence
- Evidence trail missing
- MCP server connection issues