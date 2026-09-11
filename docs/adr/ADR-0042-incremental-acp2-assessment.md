# ADR-0042: Eight-question sections for the ACP-2 assessment

- Status: Accepted by the project owner for implementation
- Date: 2026-09-11
- Decision owner: Minduel project owner, through the implementation request
- Supersedes: Conflicting ACP-1 onboarding and pre-completion game-entry requirements

## Decision

Use the owner's supplied ACP-2 v0.2 content: 128 questions, four per dimension,
32 dimensions and the supplied dimension artwork. Require eight answers before
the first game, and another eight after each completed game before the next game.
Questions 121–128 precede game 16. Queue cancellation and unfinished games do not
advance the section. The backend enforces these boundaries as well as the client.

Persist each answer and revision against the authenticated account. Resume from
the server and tolerate repeated commands. Commit the final answer, completion
state and full 32-dimensional profile atomically. Affinity-dependent services
use the completed profile only; prior game access cannot depend on partial scores.

The source's pilot/candidate designation remains accurate. Owner configuration
does not imply independent psychometric, fairness or public-release approval.
Only English question wording was supplied; Arabic UI explicitly identifies the
English content. Numeric scoring follows each supplied item's `plusOption`.

## Owner-approved question presentation

The owner subsequently selected Yes/No rewrites for the UI-11 screen design.
Each of the 128 presentation prompts expresses the source's B preference as Yes
and A as No, preserving scoring and existing responses. Rewrites are bound to the
immutable source version and ordinal; they do not modify applied migration V171.
Use the premade microphone, swipe artwork and logo, a rounded diamond card and
physical left/right gestures alongside the No/Yes buttons. Keep the current
dimension icon and progress within the eight-question section visible.

## Data and privacy

Migration V171 creates a new version and supersedes previous current vectors.
Historical questions and answers remain associated with their original version.
Existing consent, restricted vector access and retention controls continue to
apply. A completed attempt stays completed after raw-answer retention expires.
Account locks, revisions and durable command IDs protect concurrent saves.

## Verification and rollback

See [implementation and verification](../engineering/incremental-assessment.md).
Tests cover all sixteen sections, supplied content, 32 scoring dimensions, owner
isolation, retry, resume, premature completion and server game-entry gates.
Local API tests simulate completed game records for synthetic accounts; they do
not claim that sixteen full multiplayer games were played on a phone.

Rollback requires a new controlled migration and compatible application changes.
Do not edit applied V171 or re-label ACP-2 answers as ACP-1. Preserve collected
responses if a later content version is introduced.

## KB update

The owner amendment at the start of KB section 10 takes precedence over older
conflicting assessment content, onboarding and random-game prerequisites.
