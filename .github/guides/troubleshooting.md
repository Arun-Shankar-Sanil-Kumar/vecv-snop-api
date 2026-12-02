# Troubleshooting Guide

Common issues and recovery procedures for the multi-agent platform.

## 1. Handoff Failures
**Symptom**: Agent fails to provide a `HANDOFF` string or suggests an invalid next agent.
**Solution**: The `@orchestrator` should intervene and prompt the agent to follow the `state-machine.yml` protocol.

## 2. Hook Blockage
**Symptom**: A command is blocked by `deny-guard.sh` or `edit-deny.sh`.
**Solution**: 
- If the edit is legitimate, a human administrator must review the request.
- If an agent is attempting to edit `.github/hooks/`, this is a violation of safety rules.

## 3. Memory Desync
**Symptom**: Agent is unaware of a decision made in a previous session.
**Solution**: Use `mcp_basic_memory_search` with keywords related to the missing context. If the information is truly missing, dispatch `@researcher`.

## 4. Task Stagnation
**Symptom**: A task remains in `status: open` without progress.
**Solution**: The `@orchestrator` should review `plan/PROGRESS.md` and re-assign the task to a fresh agent.