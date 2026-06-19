<!--
SYNC IMPACT REPORT
==================
Version change: none → 1.0.0 (initial ratification)
Bump rationale: First formal adoption of the project constitution. MAJOR baseline
established with four core principles plus quality, workflow, and governance sections.

Modified principles: N/A (initial adoption)
Added sections:
  - Core Principles
      I.  Code Quality (NON-NEGOTIABLE)
      II. Testing Standards (NON-NEGOTIABLE)
      III. User Experience Consistency
      IV. Performance Requirements
  - Quality & Compliance Standards
  - Development Workflow & Review Gates
  - Governance
Removed sections: N/A

Templates requiring updates:
  - .specify/templates/plan-template.md          ✅ updated (Constitution Check gates filled in)
  - .specify/templates/spec-template.md          ✅ aligned (no new mandatory sections)
  - .specify/templates/tasks-template.md         ✅ aligned (phases already cover tests, perf, polish)
  - .specify/templates/checklist-template.md     ✅ aligned (general-purpose; no rewrite needed)
  - .github/copilot-instructions.md              ✅ aligned (generic reference; no agent-specific names)
  - README.md / docs/quickstart.md               ⚠ pending (not present in repo yet — create when project docs land)

Deferred / Follow-up TODOs:
  - None. All placeholders resolved.
-->

# Auto Charge Constitution

## Core Principles

### I. Code Quality (NON-NEGOTIABLE)

All code merged into the main branch MUST meet the following bar:

- Every change MUST pass the project's automated linter and formatter with zero warnings;
  formatting is enforced by tooling, not by reviewer preference.
- Public functions, modules, and exported types MUST have clear names and a single,
  documented responsibility. Names MUST be intention-revealing and free of abbreviations
  unless those abbreviations appear in the project glossary.
- Cyclomatic complexity per function SHOULD remain ≤ 10; any function exceeding the limit
  MUST include a justification comment AND a linked refactor task.
- Duplication MUST be removed when the same logic appears in three or more places (rule of
  three); copy-paste forks of business logic are forbidden.
- Every pull request MUST receive at least one approving review from a maintainer who did
  not author the change. Self-merges are prohibited outside documented emergency procedures.

**Rationale**: Auto Charge handles financial / billing flows where defects are expensive
and hard to roll back. A consistently high code-quality floor reduces incident risk and
keeps the cost of change low as the system grows.

### II. Testing Standards (NON-NEGOTIABLE)

Testing discipline is mandatory and follows Test-Driven Development:

- Tests MUST be written first, MUST be reviewed and approved alongside the requirement,
  MUST be observed failing, and only then MAY implementation begin (Red → Green → Refactor).
- Every user-facing feature MUST have: (a) unit tests for pure logic, (b) integration
  tests for any cross-service or cross-module contract, and (c) at least one end-to-end
  acceptance test traceable to a user story in the spec.
- Line coverage MUST be ≥ 85% for new or modified code; branch coverage for billing,
  payment, and money-handling code paths MUST be ≥ 95%. Coverage drops MUST block merge.
- Tests MUST be deterministic. Flaky tests MUST be either fixed within one business day
  or quarantined with a linked tracking issue; quarantined tests do not count toward
  coverage.
- Every bug fix MUST add a regression test that fails before the fix and passes after.

**Rationale**: Charging logic is irreversible in the eyes of users. Test-first work
forces clear requirements, prevents silent regressions, and provides the safety net
required to refactor confidently.

### III. User Experience Consistency

All user-facing surfaces (web, mobile, CLI, emails, receipts) MUST present a single,
coherent experience:

- A shared design system / component library MUST be the only source for primitives
  (typography, spacing, color, iconography, form controls). Ad-hoc visual primitives are
  forbidden.
- Terminology MUST be consistent across surfaces. A canonical glossary MUST exist and
  any new user-visible term MUST be added to it before shipping.
- Error states, empty states, loading states, and confirmation states MUST follow the
  same patterns across features; every new screen MUST address all four states explicitly
  before review approval.
- All user-facing strings MUST be localizable and routed through the i18n layer;
  hard-coded user-visible strings are forbidden.
- Accessibility MUST meet WCAG 2.1 AA at minimum: keyboard navigability, sufficient
  contrast, labeled controls, and screen-reader-compatible semantics are required for
  every interactive element.

**Rationale**: Trust in a billing product is built on predictability. Consistent UX
reduces user error (which becomes support cost and chargebacks) and shortens onboarding
for both customers and internal operators.

### IV. Performance Requirements

Performance is a feature and MUST be specified, measured, and defended:

- Every interactive endpoint MUST meet: p50 ≤ 200 ms, p95 ≤ 500 ms, p99 ≤ 1000 ms,
  measured under representative production-like load. Endpoints that cannot meet this
  bar MUST document the exception in the feature plan's Complexity Tracking table.
- Asynchronous / background jobs MUST publish a completion SLO (e.g., "charge
  reconciliation completes within 5 minutes for 99% of runs") and emit metrics that
  prove it.
- Every feature plan MUST declare explicit performance budgets (latency, memory,
  payload size, cold-start time as applicable) in the Technical Context section before
  implementation begins.
- Performance regressions detected in CI benchmarks MUST block merge. Any intentional
  regression requires a documented trade-off and maintainer sign-off.
- Observability is required: every service MUST emit structured logs, RED metrics
  (Rate, Errors, Duration), and traces for cross-service calls. Features without
  observability are considered incomplete.

**Rationale**: Auto Charge is a transactional system; latency and reliability directly
affect revenue and user trust. Treating performance as a first-class requirement (not a
post-launch optimization) prevents architectural debt that is expensive to repay.

## Quality & Compliance Standards

- **Security**: All dependencies MUST be scanned on every CI run; known high or critical
  CVEs MUST be remediated or have a documented, time-boxed mitigation before merge.
  Secrets MUST never be committed; secret-scanning MUST run pre-commit and in CI.
- **Data handling**: Personally identifiable information (PII) and payment data MUST be
  encrypted at rest and in transit. Logs MUST NOT contain raw card numbers, full bank
  account numbers, or other regulated data.
- **Auditability**: Any state change to a charge, refund, or user balance MUST produce
  an immutable audit log entry containing actor, timestamp, before/after state, and
  correlation ID.
- **Dependencies**: New runtime dependencies MUST be justified in the plan's research
  phase, including license review and a maintenance / activity assessment.

## Development Workflow & Review Gates

- **Spec → Plan → Tasks → Implement**: Every feature MUST flow through the Spec Kit
  workflow. Implementation work on `main` without an approved spec and plan is
  prohibited.
- **Constitution Check gate**: The plan template's Constitution Check section MUST be
  completed and passing before Phase 0 research; any violation MUST appear in the
  Complexity Tracking table with a rejected simpler alternative.
- **Definition of Done** for every task:
  1. Tests written first and now passing.
  2. Linter, formatter, type checks, security scans clean.
  3. Coverage thresholds met.
  4. Performance budgets validated (benchmark or load-test evidence linked).
  5. Accessibility and i18n checks passed for user-facing changes.
  6. Observability (logs, metrics, traces) in place.
  7. At least one independent reviewer approval.
- **Release discipline**: Releases MUST be reproducible, versioned with semantic
  versioning, and accompanied by a changelog entry. Production deploys MUST be
  reversible via a documented rollback path.

## Governance

- This constitution supersedes ad-hoc team conventions. Where a contributor guide or
  README conflicts with this document, the constitution wins until updated.
- **Amendment procedure**: Proposed amendments MUST be opened as a pull request that
  modifies `.specify/memory/constitution.md` and includes (a) the rationale, (b) the
  proposed Sync Impact Report, and (c) updates to any dependent templates and docs.
  Amendments require approval from at least two maintainers.
- **Versioning policy** (semantic):
  - **MAJOR**: Backward-incompatible governance or principle removal/redefinition.
  - **MINOR**: New principle or section added, or materially expanded guidance.
  - **PATCH**: Clarifications, wording, typo fixes, non-semantic refinements.
- **Compliance review**: Every pull request reviewer MUST verify constitution
  compliance as part of code review. A quarterly review MUST audit recent merges
  against the constitution; findings MUST be filed as issues and addressed.
- **Runtime guidance**: Agent and contributor runtime guidance lives in
  `.github/copilot-instructions.md` and any future `AGENTS.md`; those files MUST defer
  to this constitution on any conflict.

**Version**: 1.0.0 | **Ratified**: 2026-06-19 | **Last Amended**: 2026-06-19
