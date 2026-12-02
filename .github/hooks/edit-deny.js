#!/usr/bin/env node
/**
 * edit-deny.js — JavaScript equivalent of edit-deny.sh.
 * Guards against unauthorized edits to secret paths and .github enforcement files.
 */

const fs = require('fs');

// Read entire stdin
const inputBuffer = fs.readFileSync(0, 'utf8');
let data;
try {
  data = JSON.parse(inputBuffer);
} catch (e) {
  // Pass through allow if malformed to avoid breaking resolution.
  console.log(JSON.stringify({ permissionDecision: 'allow' }));
  process.exit(0);
}

// Extract fields safely
const tool_name = data.toolName || data.tool_name;
const toolArgs = data.toolArgs || data.tool_input || {};
const path = toolArgs.path || toolArgs.filePath || '';

// Default to allow if tool is not edit or create
if (tool_name !== 'edit' && tool_name !== 'create') {
  console.log(JSON.stringify({ permissionDecision: 'allow' }));
  process.exit(0);
}

// Helper to reject with proper JSON
function deny(reason) {
  console.log(JSON.stringify({
    permissionDecision: 'deny',
    permissionDecisionReason: reason
  }));
  process.exit(0);
}

// ---------------------------------------------------------------------------
// 1️⃣ Self-protection: Block edits to secret and enforcement paths
// ---------------------------------------------------------------------------
if (['edit', 'create'].includes(tool_name)) {
  const lowerPath = path.toLowerCase();

  // Block secret files (env, pem, key, etc.)
  if (/(\.env|\.env\..*)|(\.pem|\.key)|(\/id_rsa|\/id_ed25519|\/id_ecdsa)|(\/.aws\/credentials|\.ssh\/)|(\/secrets\/)/i.test(lowerPath)) {
    deny("edit-deny: '$path' is a secret path.");
  }

  // Block edits to .github/hooks and .github/agents directories
  if (lowerPath.includes('.github/hooks/') || lowerPath.includes('.github/agents/')) {
    deny("edit-deny: '$path' is an enforcement file — an agent may not edit its own .github/ guards.");
  }
}

// ---------------------------------------------------------------------------
// Default allow: No violation found
// ---------------------------------------------------------------------------
console.log(JSON.stringify({ permissionDecision: 'allow' }));