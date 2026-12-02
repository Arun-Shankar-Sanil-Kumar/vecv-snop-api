#!/usr/bin/env node
/**
 * secret-scan.js — JavaScript equivalent of secret-scan.sh.
 * Scans content for hardcoded secrets and blocks writes to sensitive paths.
 */

const fs = require('fs');

// Read entire stdin
const inputBuffer = fs.readFileSync(0, 'utf8');
let data;
try {
  data = JSON.parse(inputBuffer);
} catch (e) {
  // Deny by default if malformed (fail closed)
  console.log(JSON.stringify({
    permissionDecision: 'deny',
    permissionDecisionReason: 'secret-scan: unable to parse input'
  }));
  process.exit(0);
}

const tool_name = data.toolName || data.tool_name;
const path = data.toolArgs?.path || data.tool_input?.path || '';
const content = data.toolArgs?.content || data.tool_input?.content || '';

// Only enforce if tool is edit or create
if (tool_name !== 'edit' && tool_name !== 'create') {
  console.log(JSON.stringify({ permissionDecision: 'allow' }));
  process.exit(0);
}

// Helper to deny with proper JSON
function deny(reason) {
  console.log(JSON.stringify({
    permissionDecision: 'deny',
    permissionDecisionReason: reason
  }));
  process.exit(0);
}

// ---------------------------------------------------------------------------
// 1️⃣ Path protection: Block writes to secret-like paths
// ---------------------------------------------------------------------------
if (/(\.env|\.env\..*)|(\.pem|\.key)$|(\/secrets?\/)|\/id_rsa|\/id_ed25519/i.test(path.toLowerCase())) {
  deny(`secret-scan: refusing to write to secret-like path '${path}'`);
}

// ---------------------------------------------------------------------------
// 2️⃣ Content scanning: Detect secrets using regex patterns
// ---------------------------------------------------------------------------

// Predefine regex patterns for common secrets
const patterns = {
  'AWS Access Key': /AKIA[0-9A-Z]{16}/i,
  'GitHub Token': /gh[pousr]_[A-Za-z0-9]{36,}/i,
  'API Key': /(?:apikey|token)[\s:]+[a-zA-Z0-9-_]{20,}/i,
  'Database Password': /(?:db|password)[\s:]+[a-zA-Z0-9-_]{10,}/i,
  'Private Key': /-----BEGIN (OPENSSH|RSA) PRIVATE KEY-----/i,
};

// For each pattern, check if it appears in content
for (const [name, regex] of Object.entries(patterns)) {
  const match = content.match(regex);
  if (match) {
    // Whitelist common false positives
    const whitelistKeywords = ['example', 'placeholder', 'your_(api_)?(key)?', 'xxx', '*'];
    const whitelisted = whitelistKeywords.some(kw =>
      match[0].toLowerCase().includes(kw.toLowerCase())
    );
    if (!whitelisted) {
      deny(`secret-scan: ${name} detected in '${path}' — load from env, never hardcode.`);
    }
  }
}

// Default allow if no issues
console.log(JSON.stringify({ permissionDecision: 'allow' }));