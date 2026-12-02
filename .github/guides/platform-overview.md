# Platform Overview

This platform is designed for enterprise-grade AI collaboration, emphasizing safety, predictability, and memory persistence.

## Technical Stack
- **Governance**: `.github/` directory containing agent prompts and enforcement hooks.
- **Memory**: `basic-memory` MCP for cross-session knowledge.
- **Enforcement**: Shell-based hooks that prevent destructive actions and unauthorized file edits.
- **Collaboration**: State-machine driven agent handoffs.

## Setup
1. Ensure MCP servers (`qartez`, `serena`, `basic-memory`, etc.) are configured in `.github/mcp.json`.
2. Review the `copilot-instructions.md` for current safety rules.
3. Initialize your session by checking `recent_activity` in the basic-memory MCP.