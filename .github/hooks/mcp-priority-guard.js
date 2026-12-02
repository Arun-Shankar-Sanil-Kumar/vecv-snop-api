#!/usr/bin/env node
/**
 * mcp-priority-guard.js — JavaScript equivalent of mcp-priority-guard.sh.
 * Enforces priority tool usage (e.g., forces use of qartez, serena, etc.)
 * Blocks built-in tool calls like 'read', 'search', 'edit' when they refer to
 * built-in functionality, pushing users toward priority servers.
 */

const fs = require('fs');

// Read entire stdin
const inputBuffer = fs.readFileSync(0, 'utf8');
let data;
try {
  data = JSON.parse(inputBuffer);
} catch (e) {
  console.log(JSON.stringify({ permissionDecision: 'allow' }));
  process.exit(0);
}

const tool_name = data.toolName || data.tool_name;

// ---------------------------------------------------------------------------
// 1️⃣ Enforce Priority Tool Usage
// ---------------------------------------------------------------------------
// Block built-in tools that should not be used directly.
// Replace these calls with priority servers like 'qartez', 'serena', etc.

if (tool_name === 'read') {
  const msg = "MCP PRIORITY: Built-in 'read' is blocked. You must use 'qartez' or 'serena' for reading. If they are unavailable, STOP and ask the user for confirmation to fallback.";
  console.log(JSON.stringify({
    permissionDecision: 'deny',
    permissionDecisionReason: msg
  }));
  process.exit(0);
}

if (tool_name === 'search') {
  const msg = "MCP PRIORITY: Built-in 'search' is blocked. You must use 'qartez' or 'searxng'. If unavailable, STOP and ask the user for confirmation to fallback.";
  console.log(JSON.stringify({
    permissionDecision: 'deny',
    permissionDecisionReason: msg
  }));
  process.exit(0);
}

if (tool_name === 'edit') {
  const msg = "MCP PRIORITY: Built-in 'edit' is blocked. You must use 'serena' for precision edits. If unavailable, STOP and ask the user for confirmation to fallback.";
  console.log(JSON.stringify({
    permissionDecision: 'deny',
    permissionDecisionReason: msg
  }));
  process.exit(0);
}

// Default allow if no blocked tools invoked
console.log(JSON.stringify({ permissionDecision: 'allow' }));