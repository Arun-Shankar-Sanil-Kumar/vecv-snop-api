derives-from: [asm-cluster-moderation, verification/TASK-002-verify]
date: 2026-10-30
status: accepted

# ASM Filter Mapping Notes

- Facets filter returned FERT rows only. Do not apply selected dealer filters to the aggregate map: the displayed cluster total must still include all authorized direct dealers.
- `dealerMatch=ALL` means every selected dealer has a nonzero submission; `ANY` means at least one selected dealer has a nonzero submission. Dealer codes resolve only within direct children of the authorized cluster.
- Use `IndentReadService.toProductReference` for MPG, tonnage, fuel, and cabin normalization. The OpenAPI cabin value `NonAC` aliases the existing helper value `Non-AC` at the filter boundary.
- Status flags are AND-combined. `noentry` requires no dealer fact row and no ASM override; `exception` uses the line's open/reason-required state. Aging thresholds aggregate the existing 60-90, 90-180, and over-180 stock measures across direct cluster dealers using a bulk query.
- Segment matching is limited to explicit `eicher_segment` or `segment` attributes. Never derive R/S/D from `series` or `vehicle_class`.
- The service filter tests use mock stock values. They do not replace the live seeded-database dry-run, which must use a disposable target.
