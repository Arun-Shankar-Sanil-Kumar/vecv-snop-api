#!/usr/bin/env node
/**
 * readonly-bash-guard.js — JavaScript equivalent of readonly-bash-guard.sh.
 * Blocks file-mutating commands when READONLY_BASH_STRICT=1 is set in the environment.
 * Follows the same logic as the original Bash version for consistency.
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
const toolArgs = data.toolArgs || data.tool_input || {};
const cmd = toolArgs.command || '';

const strict = process.env.READONLY_BASH_STRICT || '0';

// If STRICT is not enabled (default), allow all operations
if (strict !== '1') {
  console.log(JSON.stringify({ permissionDecision: 'allow' }));
  process.exit(0);
}

// Validate tool_name is a shell mutation-capable agent
if (tool_name !== 'bash' && tool_name !== 'powershell') {
  console.log(JSON.stringify({ permissionDecision: 'allow' }));
  process.exit(0);
}

// Helper to block with proper JSON response
function deny(reason) {
  console.log(JSON.stringify({
    permissionDecision: 'deny',
    permissionDecisionReason: reason
  }));
  process.exit(0);
}

const reason = [];

// Redirect check (e.g., >>, >, <<)
const redirect_re = /(^|[[\s:]])[0-9]*>>?[[\s:]]*[^[\s;|&<>]+/;
if (redirect_re.test(cmd)) {
  reason.push('redirect');
}

// In-place edit checks (sed, perl)
if (/sed\s+(-[a-zA-Z]*i|--in-place)/.test(cmd)) {
  reason.push('sed -i (in-place edit)');
}
if (/perl\s+-i[...]/ .test(cmd)) {
  reason.push('perl -i (in-place edit)');
}

// tee command check
if (/tee\s+/ .test(cmd)) {
  reason.push('tee');
}

// File mutation verbs check (cp, mv, dd, etc.)
const fileMutationRe = /(^|[[\s:]])(cp|mv|dd|install|rsync|truncate|patch|ln)([\s|]+)/;
if (fileMutationRe.test(cmd)) {
  reason.push('file copy/move/patch verb');
}

// Git apply check
if (/git\s+apply/.test(cmd)) {
  reason.push('git apply (writes a diff to the tree)');
}

// Git checkout/restore check
if (/git\s+(checkout|restore)[\s]/ && !/ -b[\s:]/ .test(cmd)) {
  reason.push('git checkout/restore of a path');
}

if (reason.length > 0) {
  deny(reason.join(''));
}

// Default allow if no violations detected
console.log(JSON.stringify({ permissionDecision: 'allow' }));