---
derives-from: [plan/tasks/TASK-002-asm-cluster-moderation]
date: 2026-10-29
status: accepted
---

# CSM Submit Must Scan Every Line

`CsmSubmissionService.submit` must evaluate open-line state across the entire assigned vertical, not only the first page used by the workbook UI. Otherwise an open line after page 1 can be missed and the CSM task can be submitted incorrectly.

The submit and summary paths now page through the full line set in batches of 500 and fail closed if a page is unexpectedly empty before reaching the reported total. Keep pagination regression coverage when changing the CSM line read model.
