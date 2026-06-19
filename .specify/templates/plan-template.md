# Implementation Plan: [FEATURE]

**Branch**: `[###-feature-name]` | **Date**: [DATE] | **Spec**: [link]

**Input**: Feature specification from `/specs/[###-feature-name]/spec.md`

**Note**: This template is filled in by the `/speckit.plan` command. See `.specify/templates/plan-template.md` for the execution workflow.

## Summary

[Extract from feature spec: primary requirement + technical approach from research]

## Technical Context

<!--
  ACTION REQUIRED: Replace the content in this section with the technical details
  for the project. The structure here is presented in advisory capacity to guide
  the iteration process.
-->

**Language/Version**: [e.g., Python 3.11, Swift 5.9, Rust 1.75 or NEEDS CLARIFICATION]

**Primary Dependencies**: [e.g., FastAPI, UIKit, LLVM or NEEDS CLARIFICATION]

**Storage**: [if applicable, e.g., PostgreSQL, CoreData, files or N/A]

**Testing**: [e.g., pytest, XCTest, cargo test or NEEDS CLARIFICATION]

**Target Platform**: [e.g., Linux server, iOS 15+, WASM or NEEDS CLARIFICATION]

**Project Type**: [e.g., library/cli/web-service/mobile-app/compiler/desktop-app or NEEDS CLARIFICATION]

**Performance Goals**: [domain-specific, e.g., 1000 req/s, 10k lines/sec, 60 fps or NEEDS CLARIFICATION]

**Constraints**: [domain-specific, e.g., <200ms p95, <100MB memory, offline-capable or NEEDS CLARIFICATION]

**Scale/Scope**: [domain-specific, e.g., 10k users, 1M LOC, 50 screens or NEEDS CLARIFICATION]

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*
*Gates are derived from `.specify/memory/constitution.md` v1.0.0. Any "NO" answer
MUST be justified in the Complexity Tracking table below.*

### I. Code Quality (NON-NEGOTIABLE)

- [ ] Linter / formatter / type-check configuration covers all new code paths
- [ ] No function in the proposed design exceeds cyclomatic complexity 10 without
      a recorded justification + refactor task
- [ ] Naming and module boundaries reviewed; no duplicated business logic introduced
- [ ] PR review path identified (at least one non-author maintainer)

### II. Testing Standards (NON-NEGOTIABLE)

- [ ] TDD plan in place: failing tests will be written and reviewed before implementation
- [ ] Unit + integration + at least one E2E acceptance test per user story planned
- [ ] Coverage targets met for plan: ≥ 85% line for new code; ≥ 95% branch for
      billing / payment / money-handling paths
- [ ] Regression test strategy defined for any bug fix in scope
- [ ] No reliance on non-deterministic / flaky tests

### III. User Experience Consistency

- [ ] All new UI primitives sourced from the shared design system (no ad-hoc components)
- [ ] New user-visible terms added to the project glossary
- [ ] Every new screen specifies error, empty, loading, and confirmation states
- [ ] All user-facing strings routed through the i18n layer
- [ ] Accessibility plan meets WCAG 2.1 AA (keyboard, contrast, labels, semantics)

### IV. Performance Requirements

- [ ] Interactive endpoints in scope target p50 ≤ 200 ms, p95 ≤ 500 ms, p99 ≤ 1000 ms
      (or exception recorded in Complexity Tracking)
- [ ] Background jobs declare an explicit completion SLO and emit metrics
- [ ] Technical Context lists explicit performance budgets (latency, memory, payload,
      cold-start as applicable)
- [ ] CI benchmark / load-test strategy defined; regression-blocking gate in place
- [ ] Observability planned: structured logs + RED metrics + traces for cross-service calls

### Quality & Compliance

- [ ] Dependency / CVE scanning covers all new dependencies; high/critical CVEs
      have a remediation or time-boxed mitigation
- [ ] No PII or payment data written to logs; encryption at rest and in transit confirmed
- [ ] Audit log entries planned for every state change to charges, refunds, or balances
- [ ] New runtime dependencies justified (need, license, maintenance health)

## Project Structure

### Documentation (this feature)

```text
specs/[###-feature]/
├── plan.md              # This file (/speckit.plan command output)
├── research.md          # Phase 0 output (/speckit.plan command)
├── data-model.md        # Phase 1 output (/speckit.plan command)
├── quickstart.md        # Phase 1 output (/speckit.plan command)
├── contracts/           # Phase 1 output (/speckit.plan command)
└── tasks.md             # Phase 2 output (/speckit.tasks command - NOT created by /speckit.plan)
```

### Source Code (repository root)
<!--
  ACTION REQUIRED: Replace the placeholder tree below with the concrete layout
  for this feature. Delete unused options and expand the chosen structure with
  real paths (e.g., apps/admin, packages/something). The delivered plan must
  not include Option labels.
-->

```text
# [REMOVE IF UNUSED] Option 1: Single project (DEFAULT)
src/
├── models/
├── services/
├── cli/
└── lib/

tests/
├── contract/
├── integration/
└── unit/

# [REMOVE IF UNUSED] Option 2: Web application (when "frontend" + "backend" detected)
backend/
├── src/
│   ├── models/
│   ├── services/
│   └── api/
└── tests/

frontend/
├── src/
│   ├── components/
│   ├── pages/
│   └── services/
└── tests/

# [REMOVE IF UNUSED] Option 3: Mobile + API (when "iOS/Android" detected)
api/
└── [same as backend above]

ios/ or android/
└── [platform-specific structure: feature modules, UI flows, platform tests]
```

**Structure Decision**: [Document the selected structure and reference the real
directories captured above]

## Complexity Tracking

> **Fill ONLY if Constitution Check has violations that must be justified**

| Violation | Why Needed | Simpler Alternative Rejected Because |
|-----------|------------|-------------------------------------|
| [e.g., 4th project] | [current need] | [why 3 projects insufficient] |
| [e.g., Repository pattern] | [specific problem] | [why direct DB access insufficient] |
