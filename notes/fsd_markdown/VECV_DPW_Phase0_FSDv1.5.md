---
document_type: FSD
conversion_type: docx_to_markdown
preserve_structure: true
preserve_tables: true
preserve_requirements: true
ai_optimized: true
lossless_conversion: true
---

**VECV S&OP Transformation**

**Demand Planning Workbench**

# Functional Specification Design Document — Phase 0

*Track 1  ·  For Business Stakeholder Review & Sign-off*

| **Document Purpose:** This document defines the Phase 0 solution for the Demand Planning Workbench (T1). It is intended for business stakeholder review and sign-off, and will subsequently be handed to the UST technical team to produce the Technical Specification. |
| --- |

## Document Version Control

| **Version** | **Description** | **Author / Role** | **Date** | **Reviewer** | **Sign-off Date** |
| --- | --- | --- | --- | --- | --- |
| v1.0 | Initial draft — Phase 0 Functional Specification design for Demand Planning Workbench | Hemant<br>SCM Domain Expert / Solutions Lead | 18 Jun 2026 | — | — |
| v1.0 | Reviewer — Business / Demand Planning | Sanjay Malviya/Raj Kumar<br>VECV Demand Planner | — | Pending | — |
| v1.0 | Reviewer — Kinaxis / Functional | Ankit<br>Kinaxis Expert | — | Pending | — |
| v1.0 | Reviewer — IT | Zakaria<br>IT Reviewer | — | Pending | — |
| v1.0 | Sign-off — Business | Ekansh / Vikas<br>VECV S&OP Lead | — | Pending | — |
| v1.0 | Sign-off — IT | Manish Gupta<br>VECV IT Lead | — | Pending | — |
| v1.1 | Updated to reflect current UX prototype (v23): COCO personas, S&OP-1B revision cycle, MTO screen status; business review comments (Jun 2026) addressed inline; user stories consolidated into external tracker. | Hemanth Holla \| SCM Domain Expert / Solutions Lead | 28 Jul 2026 | — | — |
| v1.2 | Corrected S&OP-1B narrative (parity with the existing Kinaxis capability, not a new process); reframed Business Challenges around the confirmed Kinaxis sunset decision and the missing-analytics gap; | Hemanth Holla \| SCM Domain Expert / Solutions Lead | 28 Jul 2026 | — | — |
| v1.3 | IB, IS and NPI documented as fully built standalone workbenches | Hemanth Holla \| SCM Domain Expert / Solutions Lead | 05 Aug 2026 | — | — |
| v1.4 | Added Section 9, Business Logic Summary —NPI variant logic, No new scope introduced; | Hemanth Holla \| SCM Domain Expert / Solutions Lead | 06 Aug 2026 | — | — |

*Note: This document requires sign-off from both business stakeholders and IT lead before the UST technical specification build begins.*

## Contents

## 1.  Overall Objective

### Business Challenges

VECV leadership has taken the decision to sunset Kinaxis RapidResponse and move the S&OP indent cycle onto VECVplan, an in-house web-based platform that VECV will own and extend directly — rather than remain dependent on a third-party licensed tool that was never built around VECV's specific dealer network structure, its COCO outlets, or the tiered Dealer to CSM/ASM to RSM to VH to ISO moderation chain.

Moving off Kinaxis is not a like-for-like swap. Several capabilities that already work today need to be deliberately carried forward without a gap, and some longstanding process gaps need to be closed at the same time:

- COCO and regular dealer indents run through disconnected processes today, with no unified workbench for RSM and VH to moderate both channels together before they converge into a single vertical demand plan.

- The S&OP-1B revision cycle, where RSM, VH and ISO revise their numbers against a locked S&OP-1A baseline, runs inside Kinaxis today. As part of the Kinaxis sunset, VECVplan needs to reproduce this capability on the new platform from day one, with no loss of functionality during the transition.

- Plan-performance and indent-accuracy analytics that planners rely on day to day — M1-vs-ABP tracking, indent accuracy scoring, stock aging and mix visibility, rollup views by vertical — are largely manual today. These are being built directly into the Phase 0 Summary Dashboard rather than deferred to Phase 1.

VECVplan is designed to close these gaps as a Phase 0 MVP while staying build-once-extend-always: the same screens and data model are architected so that the other tracks in VECV's wider S&OP transformation — Rush Order Management, the Planning Intelligence Engine, Pipeline Intelligence, FERT Management & MDM, Supply Plan & EDD, and the Control Tower — can plug in as they come online without requiring this workbench to be rebuilt. Phase 0 deliberately keeps its own scope tight — system-recommended indent, automated alerting, and extended SAP/data integration are sequenced into Phase 1 — so the platform can go live quickly and be extended later without a rebuild.

VECVplan is VECV's in-house, web-based S&OP planning platform — purpose-built to replace Kinaxis RapidResponse as the primary demand planning tool. The Demand Planning Workbench (Track 1) is the centerpiece of Phase 0: the thirteen-persona digital workbook (five on the regular dealer network, three on the COCO channel, three on International Business, one on Institutional Sales, one on NPI) through which demand is collected from dealers, enriched and moderated tier by tier, and consolidated into a net production plan for PPC.

The governing design principle of the programme, set by leadership, is build-once-extend-always. Every component designed and built in Phase 0 is a permanent part of the final platform. Phase 1 extends the same screens, the same database, and the same codebase — it does not rebuild them. A business user who learns the Phase 0 interface is already familiar with Phase 1.

| **Phase 0 goal:** A working Demand Planning Workbench live in production — covering the full dealer indent and consolidation workflow — built on the permanent platform stack.<br>**Phase 1 goal:** The same workbench extended with planning intelligence — system-recommended indent, alert engine, and CP Intelligence Engine output feeding into every planner screen. |
| --- |

## 2.  Scope: Phase 0 vs Phase 1

The table below defines the boundary between what is built in Phase 0 and what Phase 1 adds on top. This boundary is the most important single page of this document — it defines what UST builds first, and what the business should not expect until Phase 1. The table below captured the key columns. You can refer to the UX for the more extensive set of columns.

| **Component** | **Phase 0 — Delivers** | **Phase 1 — Adds (on same screens)** |
| --- | --- | --- |
| Dealer screen | FERT-level indent entry (M1 weekly, M2/M3 monthly). Reference columns: 3M avg, 6M avg. Prior cycle indent. Auto-submit at cut-off (15th). | System Recommended Indent column. Safety stock norm. Over/under planning alert. Pipeline + retail trend columns. |
| CSM/ASM screen | Cluster-level review. Dealer layer (read-only). CSM/ASM enrichment layer (editable). Cluster aggregate auto-calculated. Override reason. Auto-submit at cut-off (16th). |  |
| RSM screen | Region-level review. Dealer + CSM/ASM layers (read-only). RSM layer (editable, top-down or FERT level). Region aggregate auto-calculated. Auto-submit at cut-off (17th). | Alert rules (volume < ABP, indent > 20% ABP, RSM <= dealer or CSM/ASM). Pipeline reference column. TIV and market share columns. |
| VH screen | Vertical-level moderation. All lower layers (read-only). VH layer (editable). Override with reason. Auto-submit at cut-off (18th). | Revenue and GM by FERT. Days-of-coverage stock review. Alert rules. Market share and profitability reports. |
| ISO screen | Sales Plan (read-only, auto-populated from VH’s submitted indent) + a separate, ISO-editable Production Requirement. ISO does not reference Dealer/CSM/ASM/RSM layers — only VH’s final number. Production Requirement carries 1st Priority and RGP fields comes from VH as well. Auto-submit at cut-offs (19th–20th) once all VH layers are submitted. | Automated safety stock norm. Submission gate checklist. Backlog management. Portal-to-PPC API replacing CSV. Full audit log. |
| Approval chain | Auto-submit at cut-offs (15th/16th/17th/18th). Email notification at each cut-off trigger. Locking: each tier locks on cut-off, view-only thereafter.<br>Email alert 2-3 days before cut-off. Alert to CSM/ASM/RSM if no dealer submission by 15th. Escalation rules. More elaborate business rules will be added. |  |
| Data / netting | 3M/6M actuals + ABP + FG inventory from SAP daily SFTP extract. Simple netting formula (VH + manual SS - FG). CSV output to PPC. WIP/RGP netting remains a PPC-owned step outside this workbench in both Phase 0 and Phase 1 (confirmed by business, Jun 2026) — not a gap to close. FERT master, billing actuals, FG inventory and dealer master are sourced via SAP BW / the enterprise data lake (see Section 6.2); ABP sourcing is an open item (Section 8.2). |  |
| COCO screens | COCO CSM/ASM, COCO RBH and COCO VH indent screens, mirroring Dealer → CSM/ASM → RSM. Dedicated COCO Dashboard for RSM and VH shows COCO-only data by vertical and city. COCO VH submission is designed to consolidate with the regular dealer-network VH view. |  |
| IB (International Business) screen | Standalone workbench (not an MTO sub-tab). Country Head → Regional Head → Global Head cascade on a single shared worksheet. M1 locked to firm orders; M2–M6 forward visibility, editable by all three roles. Sidebar filters: Region, Country, FERT, Vertical, MPG, Tonnage, Fuel, AC, Demand Segment (scoped per-country). |  |
| IS (Institutional Sales) screen | Standalone workbench, single ISO-owner login (no cascade — confirmed by the source sheet's own title). Demand Workbook (Net Qty = Demand − Opening Stock − Committed) plus a read-only Orders Tracker. |  |
| NPI (New Product Introduction) screen | New persona, not previously scoped in this document. Single NPI-owner login. Handles the three FERT/EBOM/MBOM scenarios from the business feedback document, with a non-mandatory reference-FERT-code fallback for MBOM-not-yet-available lines. Submit-freeze rule: quantities lock after submission, only the reference/FERT code stays correctable. |  |
| **What is NOT in Phase 0**<br>**(explicit exclusions)** | Statistical forecast. System Recommended Indent. AI/ML. Pipeline analytics. FERT validation. Alert engine. EDD calculation. Safety stock norm formula. Backlog management. | All of the above are Phase 1 additions layered onto Phase 0 screens. |

[IMAGE PLACEHOLDER: Embedded image 1 preserved from source DOCX.]

## 3.  Personas

Phase 0 of the Demand Planning Workbench serves thirteen personas across four parallel workflows that converge at Vertical Head or ISO: the regular dealer network (Dealer → CSM/ASM → RSM → VH), the COCO channel (COCO CSM/ASM → COCO RBH → COCO VH), International Business (IB Country Head → IB Regional Head → IB Global Head), and two single-owner logins — IS (Institutional Sales) and NPI (New Product Introduction). Each has a distinct role in the monthly S&OP indent cycle. The system enforces data-level security — each persona can only see and edit the data appropriate to their role.

| **Persona** | **Who They Are** | **Role in the Indent Cycle** | **Data Visibility & Security** |
| --- | --- | --- | --- |
| Dealer<br>(Regular) | Authorised vehicle dealers and Company Owned Company Operated (COCO) outlets across LMD, HD, and Bus verticals. | Demand originator. Enters FERT-level indent for M1 (weekly) and M2/M3 (monthly). First node in the bottom-up demand collection chain. | Can only see and edit their own dealership's data. No visibility into other dealers, CSM/ASM layer, or any layer above. Security enforced at database level, not just UI. |
| CSM/ASM<br>(Country Sales Manager) | Country-level sales managers who own a cluster of dealers within a vertical and region. | Cluster enrichment. Reviews all dealer indents within their cluster (read-only). Adds a CSM/ASM enrichment layer reflecting market knowledge beyond individual dealer inputs. | Sees all dealers within their cluster only. Cannot edit dealer numbers — dealer layer is locked and read-only. Edits only the CSM/ASM layer. |
| RSM<br>(Regional Sales Manager) | Regional sales managers who oversee multiple CSM/ASM clusters across a region and vertical. | Regional moderation. Reviews CSM/ASM and dealer layers at region level. Can take a top-down approach (set a regional total) or work at FERT level. Validates critical demand for W1. | Sees all CSM/ASMs and dealers within their region only. Cannot edit CSM/ASM or dealer numbers. Edits only the RSM layer. |
| Vertical Head<br>(VH) | Senior leaders responsible for an entire vertical (LMD, HD, or Bus) across all regions. | Vertical moderation. Final sales-side gate. Reviews all regional and cluster layers for their vertical and provides the VH-level final demand view. This is the number ISO uses as its starting point. | Sees their entire vertical only. Cannot see other verticals. Cannot edit RSM/CSM/ASM/dealer numbers. Edits only the VH layer. |
| ISO / Central Planning Moderator | VECV's Central Planning team — the internal demand planning function that consolidates all vertical inputs and produces the net plan. | National consolidation. Sees all verticals, all layers. Overrides where needed (with mandatory reason code). Performs demand netting. Releases the net production plan to PPC. | Full visibility across all verticals, all layers (read-only except their own override column). Override reason code is mandatory — system does not allow release without it. |
| IB Country Head | Business lead for International Business demand within a single country (e.g. Bangladesh). | First tier of IB moderation. Enters/moderates the shared IB worksheet for their own country — M1 locked to firm orders, M2–M6 forward months editable. | Sees and edits only their own country's rows. |
| IB Regional Head | Business lead for a cluster of IB countries (e.g. South Asia). | Regional IB moderation across the country cluster, on the same shared worksheet. | Sees all countries within their region; edits within regional scope. |
| IB Global Head | Business lead for International Business across all countries. | Global IB consolidation and moderation — top of the IB cascade, mirroring VH's role on the regular network. | Sees and edits across all IB countries and regions. |
| IS (Institutional Sales) | VECV's Institutional Sales / ISO team. | Single-owner demand submission and order tracking for institutional (government/fleet) customers — no cascade, confirmed by the source Kinaxis sheet's own title. | Full visibility and edit rights within the IS Demand Workbook and Orders Tracker; no visibility into the regular dealer network. |
| NPI (New Product Introduction) | VECV's NPI / PMO team. | Single-owner upload of the NPI vehicle plan each S&OP cycle — week-wise for the current month, monthly for forward months — with a reference-FERT-code fallback for lines awaiting a released MBOM. | Full visibility and edit rights within the NPI workbench; no cascade or visibility into other personas' data. |
| COCO CSM/ASM | COCO cluster sales managers who own a group of company-owned, company-operated outlets within a vertical. | Demand originator for the COCO channel. Enters FERT-level indent for M1 (weekly) and M2/M3 (monthly) for their COCO outlets — mirrors the Dealer role but for company-owned outlets. | Can only see and edit their own COCO cluster's data. No visibility into the regular dealer network or other COCO clusters. |
| COCO RBH (Regional Business Head) | Regional heads overseeing multiple COCO CSM/ASM clusters within a region. | Regional consolidation for the COCO channel. Reviews COCO CSM/ASM indents (read-only) and adds a COCO RBH enrichment layer — mirrors the CSM/ASM → RSM step on the regular network. | Sees all COCO CSM/ASMs within their region only. Cannot edit COCO CSM/ASM numbers — that layer is locked and read-only. |
| COCO VH | Vertical-level leaders for the COCO channel. | Vertical moderation for COCO. Reviews COCO CSM/ASM and COCO RBH layers (read-only) and enters the COCO VH final view. This is the number that is designed to merge with the regular dealer-network VH view for consolidation into a single vertical demand plan (see Section 8.3 — this consolidation is not yet fully rendered in the UX). | Sees their COCO vertical only. Cannot edit COCO RBH/CSM/ASM numbers. |

## 4.  Requirements: User Stories by Persona

The full, current set of user stories for the Demand Planning Workbench — including Phase 0/Phase 1 tagging, and live status — is maintained in the User Story Tracker.

Refer to the spreadsheet in location: Next Steps > User Stories > User Stories Modified.

*Note: earlier drafts of this document carried full story tables inline. As of this revision those are consolidated into the User Story Tracker to avoid two sources of truth drifting apart; only the Tracker should be updated going forward.*

[IMAGE PLACEHOLDER: Embedded image 2 preserved from source DOCX.]

## 5.  Indent Workflow — End to End

The following table defines the monthly indent cycle from dealer submission through to ISO release of the net production plan. This is the process backbone the Phase 0 solution is built on.

| **Step** | **Persona** | **Trigger** | **What They Do** | **Cut-off** | **Output to Next Step** |
| --- | --- | --- | --- | --- | --- |
| 1 | Dealer | Cycle opens 1st of month.<br>Alert 2-3 days before cut-off (Phase 1). | Enters indent at FERT level for M1 (weekly) and M2/M3. Reviews 3M/6M avg, ABP, prior cycle. Submits manually or allows auto-submit. | 15th midnight<br>Auto-submit 16th 00:00:01 | Dealer indent quantities locked and visible to CSM/ASM. |
| 2 | CSM/ASM/ASM | Notified when dealer cut-off fires. | Reviews all dealer indents in cluster (read-only). Adds CSM/ASM enrichment layer. Records override reason if deviating from dealer aggregate. | 16th midnight<br>Auto-submit to RSM | CSM/ASM/ASM layer + dealer layer passed to RSM. |
| 3 | RSM | Notified when CSM/ASM cut-off fires. | Reviews CSM/ASM and dealer layers at region level. Enters RSM layer (top-down or FERT-level). Validates W1 critical/high-priority demand. Records override reason. | 17th midnight<br>Auto-submit to VH | RSM layer + lower layers passed to VH. |
| 4 | Vertical Head | Notified when RSM cut-off fires. | Reviews all three lower layers for their vertical. Enters VH final view. Records override reason if deviating significantly from RSM. | 18th midnight<br>Auto-submit to ISO | VH indent passed to ISO as the demand input. |
| 5 | ISO / Central Planning | Notified when all VH layers are submitted. | Sees all four layers consolidated. Overrides where needed (mandatory reason code). Enters manual SS qty. System calculates net production requirement. Reviews submission status — all VH must be in before release. | 19th–20th<br>(all VH must have submitted) | Net production plan (week-wise, by FERT) exported as CSV to PPC. |
| 6 | PPC | Receives CSV net plan from ISO. | Reviews net production requirement. Incorporates into production scheduling process. | — | Production plan (outside scope of Phase 0 workbench). |

*Note: If a tier does not submit by their cut-off, the system auto-submits whatever has been entered. If nothing has been entered, the prior cycle value is used as the default. This rule must be confirmed with business before build starts (see Section 8 — Open Items).*

### S&OP-1B Revision Cycle

After the S&OP-1A cycle locks at ISO, a second revision cycle — S&OP-1B — opens for RSM, VH and ISO only. Dealer and CSM/ASM submissions remain locked from 1A and are shown read-only for reference; they do not get a revision window. In the RSM, VH and ISO screens, 1B adds an S&OP-1 (Locked) reference column alongside an S&OP-2 (Comparison) column, so the moderator can see the locked baseline and the revised number side by side. This mirrors the S&OP-1B capability that runs inside Kinaxis today; as VECVplan replaces Kinaxis, this section confirms VECVplan is designed to carry that capability forward without a gap, consistent with the confirmed decision that only RSM, VH and ISO carry revision/edit capability post-15th — Dealer and CSM/ASM indent only for S&OP-1A.

## 6.  Solution Design — Phase 0

This section describes the solution design for Phase 0 of the Demand Planning Workbench. It covers screen design, data and fields, approval chain logic, and demand netting. Detailed supporting materials are referenced as attachments.

### 6.1  Screen Design

The Demand Planning Workbench is built as a web application in the style of a planning workbook — dense, structured grids with frozen left columns (FERT code, description, segment), reference data columns to the left, editable input columns in the centre, and calculated summary columns to the right. This design is intentionally close to the Kinaxis workbook style, to minimise the learning curve for planners who have used Kinaxis.

The application is built on the permanent stack & same stack is used for Phase 1 and beyond — no rebuild.

The same screens and data model are also designed to remain compatible with the other tracks in VECV's wider S&OP transformation as they come online — Rush Order Management, the Planning Intelligence Engine, Pipeline Intelligence, FERT Management & MDM, Supply Plan & EDD, and the Control Tower — so those capabilities extend this workbench rather than requiring a parallel or replacement system.

A persistent top navigation bar shows the current S&OP cycle stage (e.g., Dealer submitted, CSM/ASM pending), cut-off countdown for the active stage, and a Phase 0 / Phase 1 indicator. Phase 0 / Phase 1 indicators are dummy and will be removed during development.

| **Attachment A — UX Prototype:** Detailed screen designs for all thirteen persona screens across five linked files, with Phase 0 / Phase 1 toggle. See attached files: VECVplan-Demand-Planning-Workbench-Phase0.html (main — Dealer/CSM/ASM/RSM/VH/ISO), VECVplan-COCO-Workbench-Phase0.html, VECVplan-IB-Workbench-Phase0.html, VECVplan-IS-Workbench-Phase0.html, VECVplan-NPI-Workbench-Phase0.html<br>The detailed prototypes are present in sharepoint. |
| --- |

### 6.2  Data, Fields & Source Systems

#### "This section (Data, Fields & Source Systems) reflects analysis already completed by UST — source systems, field-level mapping, and refresh frequency have been identified for each data entity. No further input needed from the business side here; treating this section as closed."

### 6.3  Approval Chain & Cut-off Logic

The approval chain is the core workflow of Phase 0. It enforces the monthly S&OP cycle discipline through automatic locking, auto-submission, and email notification.

| **Rule** | **Detail** |
| --- | --- |
| Cut-off dates | Dealer: 15th midnight. CSM/ASM: 16th midnight. RSM: 17th midnight. VH: 18th midnight. If cut-off date is a public holiday, cut-off moves to the prior working day. |
| Auto-submit | At cut-off time, the system automatically submits whatever has been entered by that tier. Manual submission before cut-off is also available. |
| Locking | Each tier's data locks at their cut-off. Once locked, the data is read-only for that tier. Dealer cannot edit after 15th; CSM/ASM cannot edit after 16th; and so on. |
| Email notification | An email is sent to the relevant next-tier personas when a tier's cut-off fires (or the tier manually submits). ISO is notified when all VH layers are submitted. |
| Default on auto-submit if no entry | If a tier has not entered any data and cut-off fires, the prior cycle's value for that tier is used as the submitted value. This must be confirmed with business — see Open Items. |
| Release gate | ISO cannot release the net plan to PPC until all VH layers show as submitted. The release button is disabled until all verticals are in. |
| Override reason | RSM, VH, and ISO must enter a reason code or reason text when their layer deviates from the tier below. This is enforced in Phase 0 and carries forward as an immutable audit log in Phase 1. |

### 6.4  Demand Netting (ISO Screen)

This section describes netting purely from VH's own submitted indent (the regular dealer network). In practice, the demand feeding into this step needs to be consolidated across all parallel channels — the regular network (via VH), COCO (via COCO VH), NPI, IB (via IB Global Head), and Institutional Sales — into one net production requirement before it's handed to PPC. That consolidation logic and screen(s) don't exist yet in the current design or UX. Flagging this now as a business requirement so it's scoped ahead of development — the actual screen design will follow once development starts. High-level objective: take the intents coming in from all channels and process them into a single production requirement before handoff to production.

### 6.4  EPS(Engine Power Solutions)

#### There is requirement for another persona: EPS. This will be a standalone page, structured similarly to Institutional Sales (IS) or NPI — single-owner, no cascade. The UX for this screen has not been designed yet; it will be a simple page, and detailed requirements will be provided before development starts. Flagging it now, ahead of time, so it's captured in scope. Note: this connects to the existing 'EPS tab' placeholder already noted in this document as pending structure from business — this entry formalizes it as its own standalone screen rather than a tab within another persona's view.

### 6.5  Additional Details: Most of the below details are present in the UX screens. They have been re-iterated here.

| **Area / Screen** | **Open Item** |
| --- | --- |
| Dealer | If a Dealer submits nothing by its cut-off, the prior cycle's value is used as the default; |
| VH screen | RGP plan process and Model Year process need to be reflected in the VH screen design. |
| Dealer screen | Dealer opening FG inventory and “as on date” inventory details need to be captured; not currently a field. |
| VH | VH need a separate view/summary of COCO indents alongside the regular dealer-network view. |
| All indenting screens | Filters must be configurable per vertical rather than fixed — HD uses tonnage (18/19/22/24T), LMD uses MPG series (6000 series), Bus uses body type (cowl/bus), 4x2 uses wheelbase (2022/2024). Left filter panel to be made comprehensive. |
| Flexible Approval workflow | ASM will be added to the active workflow instead of CSM; system will be built with a configurable workflow engine so an approval layer can be inserted later without code changes. |
| Workflow in case of vacant positions | Where an position is vacant, the workflow will wait for sometime before moving to the next position in the hierarchy |
| Persona transfer / exit | Need a process on how to handle the persona exits/transfers — via change request or automatically. |
| All indenting screens | Filter, sort, and hide/unhide column options are requested across indenting screens. |
| Indent templates | Zero-quantity line items should not be visible in any indent template. |
| IS — Demand Netting & Moderation | The two forward-month projection columns need to be editable to allow manual upload of the forecast plan. |
| IS — Demand Indent workbook | Order column total should sum all orders; inserting a new record in the projection column does not work — updates only possible against existing orders. |
| IS — Plan override | Week-wise (4-week) IS plan override requested, matching the capability already available for the Private market, to monitor critical orders across IS MTOs. |
| Sales Demand Indent — Auto-submit (S&OP-2) | Auto-submit for RSM and VH indent requested for S&OP-2, matching existing S&OP-1 capability. \\ |
| Sales Demand Indent — Auto-copy | Indent should auto-copy up the chain with auto-submit: Dealer→CSM, CSM→RSM, RSM→VH. |
| Dealer Indent — FERT code | Manual upload of FERT code requested, displayed in the indent workbook across verticals; other codes remain selectable via the existing Add/New FERT Code feature. |
| IS Order Tracker — EDD | EDD column in the IS Order List should reflect correct details against IS order numbers. |

## 7.  What Phase 1 Adds

*A Phase 1 Solution Design Document will be produced separately, extending this document, once Phase 0 is in production and learnings from the first live cycles are available.*

## 8.  Open Items

This section is a running log of unresolved questions, pending business decisions, and known defects raised across design reviews and stakeholder walkthroughs, consolidated here so they are tracked in one place ahead of the UST technical build. Items are tagged OI-01 through OI-22 for cross-reference elsewhere in this document; status reflects the position as of this revision.

## 9.  Business Logic Summary (Quick Reference)

This section is a standalone 1–2 page summary of the core business rules the workbench enforces, independent of screen design — intended as a quick reference for anyone who needs the logic without reading the full design. It restates rules already detailed in Sections 2–6; it does not introduce new scope.

### 9.1  Who Plans, In What Order

Demand flows bottom-up through four parallel chains, all converging at Vertical Head (VH) and then into ISO for national consolidation: the regular dealer network (Dealer → CSM/ASM → RSM → VH), COCO (COCO CSM/ASM → COCO RBH → COCO VH), International Business (IB Country Head → IB Regional Head → IB Global Head), and two single-owner chains with no cascade — Institutional Sales (IS) and NPI. Each tier can only see and edit its own layer; everything below is read-only reference and everything above does not exist from that tier’s point of view (see Section 3, Data Visibility & Security).

### 9.2  The Monthly Cycle & Locking

Each tier has a cut-off (Dealer 15th, CSM/ASM 16th, RSM 17th, VH 18th, ISO 19th–20th; Section 6.3). At cut-off, whatever has been entered auto-submits and locks — the tier below can no longer edit it, and the tier above sees it as its starting reference. If a tier enters nothing, the prior cycle’s value is used as the default; this default rule is still pending business confirmation (Open Item OI-01). A second revision window, S&OP-1B, then opens for RSM, VH and ISO only, against the locked S&OP-1A baseline — Dealer and CSM/ASM do not get a second pass (Section 5, S&OP-1B Revision Cycle).

### 9.3  Overrides Carry a Reason

Whenever RSM, VH or ISO changes a number handed up from the tier below, it must attach a reason code or free-text justification. This becomes a permanent, immutable audit log carried forward into Phase 1 (Section 6.3, Override Reason).

### 9.4  ISO’s Consolidation Logic

ISO does not reference the Dealer, CSM/ASM or RSM layers at all — its only input is VH’s final submitted number, shown as a read-only Sales Plan block (current month weekly, plus two months forward). In practice, the demand feeding into this step needs to be consolidated across all parallel channels — the regular network (via VH), COCO (via COCO VH), NPI, IB (via IB Global Head), and Institutional Sales — into one net production requirement before it's handed to PPC.

### 9.5  Net Production Formula (Phase 0)

Net Production Requirement  =  VH Indent (or ISO override)  +  Manually entered Safety Stock  −  FG Inventory on Hand.

WIP and RGP netting remain a PPC-owned step outside the workbench for Phase 0 — this is a scope boundary, not a gap. Note: a live contradiction has been flagged against this position — the Aug-3 2026 transcript shows RGP being entered directly inside ISO’s own screen, which conflicts with the “PPC owns it” position confirmed in June 2026. This is unresolved; see Open Item OI-07 and the note after Section 6.4.

### 9.6  NPI’s Variant Logic

NPI demand is entered against one of three scenarios per FERT: EBOM and MBOM both available (standard case); FERT code only; or FERT and EBOM available but MBOM not yet released. In the third case, a non-mandatory reference-FERT-code is entered as a stand-in and the line is alert-flagged. Once a cycle is submitted, quantities freeze — only the reference code stays editable, and only on rows that used the fallback (Section 3, NPI persona; Attachment A, VECVplan-NPI-Workbench-Phase0.html).

## 10.  Attachments

| **Attachment** | **Description** | **File Name** |
| --- | --- | --- |
| Attachment A | UX Prototype — interactive Phase 0 portal mockup showing all thirteen persona screens with Phase 0/Phase 1 toggle. | VECVplan-Demand-Planning-Workbench-Phase0.html + 4 linked files (COCO, IB, IS, NPI) — see Table 6 |
| Attachment C | User Story Tracker — the current source of truth for all Phase 0/Phase 1 user stories across all personas | [external spreadsheet — link provided in the section, |

*Note: Attachments A and B are to be embedded by Hemanth before the document is circulated for review and sign-off; Attachment C (User Story Tracker) is referenced externally rather than embedded, so it stays in sync with the live tracker. None are included in this version.*
