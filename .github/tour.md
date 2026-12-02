# Project Tour

Welcome to the Multi-agent Coding Platform. This project implements a highly structured collaboration environment where 9 specialized agents work together under a strict handoff protocol (User $\rightarrow$ Prompt-Builder $\rightarrow$ Orchestrator $\rightarrow$ ...).

## Core Philosophy
No single agent has unrestricted access. Work is partitioned by role to ensure quality, security, and architectural integrity.

## How to Navigate
- **Governance**: Check `.github/` for agents, hooks, and instructions.
- **Planning**: Tasks are located in the `plan/` directory.
- **Memory**: The project state is persisted using the `basic-memory` MCP server.
- **Evidence**: Runtime observations and test results are stored in `.github/evidence/`.

## Getting Started
1. Read `.github/copilot-instructions.md` to understand the rules of engagement.
2. Review the Agent definitions in `.github/agents/`.
3. Consult the `basic-memory` MCP for current project context.