# Permissions — Permission Model Reference

## Overview

This document defines the permission model for the multi-agent governance system. It specifies what each agent can and cannot do, and how permissions are enforced.

## Permission Model

### Fail-Closed
If a capability is not explicitly allowed, it is denied. This ensures security by default.

### Capability-Based
Permissions are based on capabilities, not roles. Each agent has specific capabilities assigned.

### Platform-Specific Enforcement
- **Copilot CLI**: Shell hooks + prompt rules (best-effort)
- **Claude**: Prompt-level permissions (best-effort)

## Agent Capabilities

### Orchestrator
- **Capabilities**: None (dispatches via chat only)
- **Enforcement**: Prompt-level only
- **Notes**: Does not edit code or run bash

### Architect
- **Capabilities**: edit_plan, edit_notes
- **Enforcement**: Prompt-level + hook validation
- **Edit Scope**: plan/**, notes/memory/**

### Coder
- **Capabilities**: edit_code, run_bash
- **Enforcement**: Shell hooks + prompt rules
- **Edit Scope**: Full codebase

### Debugger
- **Capabilities**: edit_notes, run_bash_guarded
- **Enforcement**: Shell hooks with restrictions
- **Edit Scope**: notes/memory/**

### Researcher
- **Capabilities**: edit_notes, network_access
- **Enforcement**: Prompt-level + network hooks
- **Edit Scope**: notes/research/**

### Reviewer
- **Capabilities**: read_only
- **Enforcement**: Prompt-level only
- **Edit Scope**: None

### Reflector
- **Capabilities**: edit_notes
- **Enforcement**: Prompt-level only
- **Edit Scope**: notes/memory/reflections/**

## Enforcement Mechanisms

### Shell Hooks (Copilot CLI)
Located in `.github/hooks/`:

1. **deny-guard.sh** — Hard blocks and ask-gated commands
2. **edit-deny.sh** — Blocks edits to enforcement files
3. **secret-scan.sh** — Scans for hardcoded secrets
4. **readonly-bash-guard.sh** — Restricts bash for read-only agents
5. **mcp-memory-guard.sh** — Guards MCP server memory access

### Prompt Rules (All Platforms)
Agent definitions include permission rules in their prompts:
- Edit scope restrictions
- Bash command restrictions
- Network access restrictions
- Handoff protocol requirements

## Blocked Actions (All Agents)

### Git Operations
- `git push --force` / `git push -f`
- `git reset --hard`
- `git clean -fd`
- Direct commits to main/master

### File Operations
- Edit `.github/hooks/**`
- Edit `.github/agents/**`
- Edit `.github/policy/**`
- Edit `.env`, `.env.*`, `*.pem`, `*.key`, `id_rsa`, `.aws/credentials`, `.ssh/*`, `secrets/*`

### Command Operations
- `rm -rf`
- `npm publish`
- `curl` (blocked, use researcher)
- `wget` (blocked, use researcher)

### Secret Operations
- Hardcode credentials, API keys, or tokens
- Reference secret paths in bash commands

## Ask-Gated Actions

These actions require human confirmation:
- `git push` (any push)
- `npm install`
- `pnpm install`
- `pip install`

## File Size Limits

- **Maximum**: 200 lines per new file
- **Recommendation**: Split files approaching limit
- **Enforcement**: Manual review during code review

## Branch Protection

### Main/Master Branch
- No direct commits allowed
- Must create topic branches
- Requires review approval

### Topic Branches
- Can be created freely
- Must follow naming conventions
- Must pass pre-commit hooks

## Review Requirements

### Code Review
- All changes require review
- Reviewer must be assigned
- Review status must be "reviewed"

### Validation
- All tests must pass
- No linting errors
- No security issues

## Handoff Protocol

### Required Format
```
HANDOFF: status=<STATUS> next=<AGENT> reason="<WHY>"
```

### Validation
- Status must be from allowed values
- Next agent must be from allowed values
- Reason must be non-empty

### Enforcement
- Orchestrator validates HANDOFF lines
- Malformed HANDOFF stops workflow
- Human intervention required for recovery

## Platform-Specific Notes

### Copilot CLI
- Shell hooks provide enforcement
- Prompt rules in agent definitions
- No machine-enforced handoff protocol

### Claude
- CLAUDE.md as entry point
- Prompt-level permissions only
- No shell hooks

## Customization

### Adding New Capabilities
1. Add to agent-capability-matrix.yml
2. Update agent definitions
3. Add enforcement hooks if needed
4. Document in this file

### Modifying Permissions
1. Update agent-capability-matrix.yml
2. Test changes thoroughly
3. Update documentation
4. Communicate to team

## Troubleshooting

### Permission Denied Errors
1. Check agent capabilities in agent-capability-matrix.yml
2. Verify hook configurations
3. Review prompt rules in agent definitions
4. Check file permissions

### Hook Execution Issues
1. Verify hook scripts are executable
2. Check hook syntax
3. Review hook logs
4. Test hooks manually

### Handoff Protocol Issues
1. Verify HANDOFF format
2. Check status values
3. Review routing table
4. Test with simple task