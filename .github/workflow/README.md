# Workflow Overview

A strict multi-agent collaboration flow. Capability is deliberately split: the
agent that decides what to build is not the agent that builds it, and neither
one certifies that it is done.

Agent definitions live in [`.github/agents/`](../agents/). Valid transitions are
declared in [`state-machine.yml`](./state-machine.yml). New work items use
[`task-template.md`](./task-template.md).

## Handoff protocol

Every agent ends its turn with exactly one line:

```
HANDOFF: status=<STATUS> next=<AGENT> reason="<WHY>"
```

No hook validates this — it is enforced by agent prompt only. See
[`.github/hooks/README.md`](../hooks/README.md) for what is and isn't mechanically enforced.

## The cycle

Every arrow below is one declared `HANDOFF` line. There are 18 of them and
this chart shows all 18 — there is no other way out of any box.

```mermaid
flowchart TD
    START([Someone asks for something]) --> A

    A{{"ARCHITECT<br/>plans the work"}}
    A -->|"a task already covers this"| XD([STOP · ask a human])
    A -->|"something else is more urgent"| XW([STOP · ask a human])
    A -->|"I can't plan this yet"| XB([STOP · ask a human])
    A -->|"I need a fact first"| R{{"RESEARCHER<br/>looks it up"}}
    R -->|"note written"| A
    A -->|"plan is ready"| C

    C{{"CODER<br/>writes the code"}}
    C -->|"this plan can't be built"| A
    C -->|"I hit a bug"| D2
    C -->|"done, but needs a real run"| D1
    C -->|"done, tests are enough"| V

    D1{{"DEBUGGER · mode A<br/>runs it for real"}}
    D1 -->|"it works"| V
    D1 -->|"small mistake"| C
    D1 -->|"the plan was wrong"| A

    D2{{"DEBUGGER · mode B<br/>finds the cause"}}
    D2 -->|"found it, here's the fix"| C
    D2 -->|"gave up after 3 tries"| XS([STOP · ask a human])

    V{{"REVIEWER<br/>approves or rejects"}}
    V -->|"approved"| DONE([✅ DONE])
    V -->|"the code is wrong"| C
    V -->|"the plan is wrong"| A

    style DONE fill:#1a7f37,color:#fff
    style XD fill:#8b5a00,color:#fff
    style XW fill:#8b5a00,color:#fff
    style XB fill:#8b5a00,color:#fff
    style XS fill:#8b5a00,color:#fff
```

### The same chart as plain-English what-ifs

| Where you are | What if… | Status emitted | Goes to |
|---|---|---|---|
| **architect** | a task already covers this | `DUPLICATE` | human — stop |
| | another task must go first | `WRONG-PRIORITY` | human — stop |
| | a needed fact is missing | `NEEDS-RESEARCH` | researcher |
| | the requirement has a gap | `BLOCKED` | human — stop |
| | the plan is complete | `READY` | coder |
| **researcher** | note written to `notes/research/` | `RESEARCH-DONE` | architect |
| **coder** | the plan contradicts itself | `BLOCKED-DESIGN` | architect |
| | a bug it can't diagnose | `BLOCKED-BUG` | debugger (mode B) |
| | built, needs a live/container run | `DONE-NEEDS-VERIFY` | debugger (mode A) |
| | built, red→green is enough proof | `DONE` | reviewer |
| **debugger** (mode A) | the live run passed | `VERIFY-PASS` | reviewer |
| | failed on a mechanical defect | `VERIFY-FAIL-MECH` | coder |
| | failed because the design is faulty | `VERIFY-FAIL-DESIGN` | architect |
| **debugger** (mode B) | root cause found at `file:line` | `ROOTCAUSE-READY` | coder |
| | no cause after 3 rounds | `STUCK` | human — stop |
| **reviewer** | all items complete, no P0/P1 | `PASS` | ✅ done |
| | omitted item, P0/P1, drift, mutation | `FAIL-MECH` | coder |
| | built as planned, ask still unmet | `FAIL-DESIGN` | architect |

### Reading the chart

There are **six** ways out of the system: one success (`PASS`) and five stops
that need a human (`DUPLICATE`, `WRONG-PRIORITY`, `BLOCKED`, `STUCK`).
Everything else is a loop back into the triangle of architect → coder → review.

Three arrows point **back to the coder** — that is the only box allowed to
change source. Four point **back to the architect** — that is the only role
allowed to change a plan.

## The debugger has two modes

Its exits only make sense once you separate why it was called.

| Entered via | Role | Possible exits |
|---|---|---|
| `DONE-NEEDS-VERIFY` | **Verifier** — runs it for real | `VERIFY-PASS`, `VERIFY-FAIL-MECH`, `VERIFY-FAIL-DESIGN` |
| `BLOCKED-BUG` | **Investigator** — finds root cause | `ROOTCAUSE-READY`, `STUCK` |

Every `VERIFY-*` status belongs to the first mode; `ROOTCAUSE-READY` belongs to
the second. The debugger never applies a fix itself — it hands the coder a
minimal fix or routes the problem up.

## Four rules that explain every arrow

**1. Only the reviewer can end a task successfully.**
`VERIFY-PASS` is not approval. It means "it genuinely runs," and still routes to
the reviewer. `PASS` is the single successful exit from the whole system.

**2. Only the coder writes product source.**
That is why `ROOTCAUSE-READY`, `VERIFY-FAIL-MECH` and `FAIL-MECH` all land on
the same box. The debugger diagnoses, the reviewer judges, neither one edits.

**3. Only the architect can edit a plan.**
The coder may change nothing in a TASK file except `status:` and the step
checklist. So when the plan itself is wrong, no other role *can* fix it —
hence every `*-DESIGN` status points at the architect.

**4. "MECH or DESIGN" is one question, asked three times.**

> Is the problem the work, or the instructions?

- **coder → architect** (`BLOCKED-DESIGN`) — asked *before* building: "I can't
  build this without violating your own integration contract."
- **debugger → architect** (`VERIFY-FAIL-DESIGN`) — asked *after* running it:
  "It runs, and the design is faulty."
- **reviewer → architect** (`FAIL-DESIGN`) — asked *after* reading it: "This was
  built exactly as planned and still doesn't meet the ask."

Work problems go to the coder. Instruction problems go to the architect.
A design fault is never patched in place — it goes back so it becomes a
reflection in `notes/memory/reflections/`, which the architect must read before
writing any future plan. That loop is the system's memory; a silent patch
destroys it.

## Artifact ownership

| Path | Written by |
|---|---|
| `plan/tasks/TASK-NNN.md` | architect (coder may only flip `status:` + checklist) |
| `plan/PROGRESS.md` | architect |
| `notes/research/<slug>.md` | researcher **only** — sole wiki writer |
| `notes/memory/<slug>.md` | architect (ADRs), coder (gotchas) |
| `notes/memory/reflections/` | reflector *(not implemented)* |
| `notes/memory/verification/` | debugger |
| `src/**` | coder **only** |
| `.github/hooks\|agents` | nobody — blocked by `edit-deny.js` |

## Current implementation status

Four of the nine documented agents have no definition file:
**prompt-builder**, **orchestrator**, **reflector**, **git-guardian**.

The first two are the entry point and the router, so the cycle above cannot
start on its own today — agents must be invoked manually (`@architect ...`,
then `@coder ...`). Their intended transitions are preserved under
`planned_transitions:` in [`state-machine.yml`](./state-machine.yml).
