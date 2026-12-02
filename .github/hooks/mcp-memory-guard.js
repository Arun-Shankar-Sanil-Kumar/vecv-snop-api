#!/usr/bin/env node
/**
 * mcp-memory-guard.js — JavaScript equivalent of mcp-memory-guard.sh.
 * Blocks write-class operations on basic-memory MCP tools.
 * This script is designed to be used as a preToolUse hook.
 */

const fs = require('fs');

// Read entire stdin
const inputBuffer = fs.readFileSync(0, 'utf8');
let data;
try {
  data = JSON.parse(inputBuffer);
} catch (e) {
  // Allow malformed input to pass through
  console.log(JSON.stringify({ permissionDecision: 'allow' }));
  process.exit(0);
}

const tool_name = data.toolName || data.tool_name;
const tool_input = data.toolArgs || data.tool_input || {};

// Flag to identify basic-memory tools
let is_basic_memory = false;

// Step 1: Match tool_name against known patterns
if (tool_name?.match(/^basic-memory|^basic-memory|basic_memory|basicMemory)) {
  is_basic_memory = true;
}

// Step 2: Match against tool_input (e.g., when tool_name is generic but input contains "basic-memory")
if (!is_basic_memory && tool_input?.toString && tool_input.toString().match(/basic-memory|basic_memory/)) {
  is_basic_memory = true;
}

// Step 3: If not recognized as basic-memory, allow all operations
if (!is_basic_memory) {
  console.log(JSON.stringify({ permissionDecision: 'allow' }));
  process.exit(0);
}

// Step 4: Determine operation type from tool input
let operation;
try {
  // Extract operation from various possible paths
  const tool_args = typeof tool_input === 'object' ? tool_input : {};
  const tool_input_str = JSON.stringify(tool_input);
  const matches = tool_input_str.match(/"(write|create|update|delete|edit|move|put|append|upsert|patch)"/i);
  operation = matches ? matches[1].toLowerCase() : '';
} catch (e) {
  operation = '';
}

// Step 5: Define write indicators and check if operation is write-type
const write_indicators = ['write', 'create', 'update', 'delete', 'edit', 'move', 'put', 'append', 'upsert', 'patch'];
const is_write = write_indicators.includes(operation);

// Step 6: Block write operations with specific deny message
if (is_write) {
  const message = 'mcp-memory-guard: basic-memory write operations are denied by policy. Use researcher dispatch for memory writes.';
  console.log(JSON.stringify({
    permissionDecision: 'deny',
    permissionDecisionReason: message
  }));
  process.exit(0);
}

// Default allow if no violation
console.log(JSON.stringify({ permissionDecision: 'allow' }));