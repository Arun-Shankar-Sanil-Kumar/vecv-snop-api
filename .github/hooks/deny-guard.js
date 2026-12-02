#!/usr/bin/env node
/**
 * deny-guard.js — JavaScript equivalent of deny-guard.sh.
 * Reads JSON from stdin, emits permissionDecision JSON on stdout.
 * - Migrated from Bash to Node.js for cross-platform compatibility.
 * - Retains all logic: enforcement file protection, command blocking, secret scanning.
 */

const fs = require('fs');

// Read entire stdin stream
const inputBuffer = fs.readFileSync(0, 'utf8');
let data;
try {
  data = JSON.parse(inputBuffer);
} catch (e) {
  // If input is empty or malformed, exit quietly to avoid breaking resolution.
  process.exit(0);
}

// Extract relevant fields with fallback to original casing
const toolName = data.toolName || data.tool_name;
const toolArgs = data.toolArgs || data.tool_input || {};
const cmd = toolArgs.command || toolArgs.cmd || '';
const path = toolArgs.path || toolArgs.filePath || '';

// Helper to emit a deny decision with proper JSON formatting
function deny(reason) {
  console.log(JSON.stringify({
    permissionDecision: 'deny',
    permissionDecisionReason: reason
  }));
  process.exit(0);
}

// ---------------------------------------------------------------------------
// 1️⃣ Self-protection: Prevent agents from editing their own enforcement files
// ---------------------------------------------------------------------------
if (['edit', 'create'].includes(toolName)) {
  const lowerPath = path.toLowerCase();

  // Block attempts to edit files inside .github/hooks or .github/agents
  if (lowerPath.includes('.github/hooks/') || lowerPath.includes('.github/agents/')) {
    deny(`deny-guard: edit of enforcement file '${path}' blocked — an agent may not edit its own .github/ guards.`);
  }

  // Block edits to common secret and credential files
  if (
    lowerPath.match(/\.(env|env\..*)|(\.pem|\.key)|(\/id_rsa|\/id_ecdsa|\/id_ed25519)|(\/.\.aws\/credentials|\.ssh\/)|(\/secrets\/)/i)
  ) {
    deny(`deny-guard: edit of secret path '${path}' blocked.`);
  }
}

// ---------------------------------------------------------------------------
// 2️⃣ Command Guard: Block destructive or disallowed shell commands
// ---------------------------------------------------------------------------
if (['bash', 'powershell'].includes(toolName)) {
  // Block dangerous rm -rf operations
  if (/rm\s+-rf/.test(cmd)) {
    deny("deny-guard: 'rm -rf' blocked.");
  }

  // Block npm publish operations (potentially sensitive)
  if (/npm\s+publish/.test(cmd)) {
    deny("deny-guard: 'npm publish' blocked.");
  }

  // Block force-push operations (git push --force or git push -f)
  if (/git\s+push\s+(--force|-f)/i.test(cmd)) {
    deny("deny-guard: force-push blocked.");
  }

  // Block hard-reset operations (git reset --hard)
  if (/git\s+reset\s+--hard/.test(cmd)) {
    deny("deny-guard: 'git reset --hard' blocked.");
  }
}

// ---------------------------------------------------------------------------
// 3️⃣ Default allow: Ensure termination without emitting extra output
// ---------------------------------------------------------------------------
console.log(JSON.stringify({ permissionDecision: 'allow' }));