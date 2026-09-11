# Incremental ACP-2 assessment

The owner requested this workflow on 11 September 2026. It supersedes the older
100-question onboarding requirement and the previous synthetic local pack.

## Game entry and persistence

- The first section contains questions 1–8 and precedes the first game.
- Each completed game unlocks the next eight questions. Before game 16 the user
  answers questions 121–128. Subsequent games require no more initial assessment.
- The server counts persisted `COMPLETED` battles for this assessment attempt.
  Queue cancellation, a refused match, reconnecting, and an unfinished or terminated
  battle do not consume a section. Repeated status requests never advance it.
- Every answer is saved under the authenticated account, assessment version and
  item. Account-row transaction locking serializes creation, answer revisions and
  completion. Client command IDs provide durable retries across backend restarts.
- New answers cannot skip unanswered questions or cross the currently unlocked
  section. Earlier answers in the current section can be revised; sections belonging
  to already completed games cannot be changed during this attempt.
- GET returns the server revision and the owner's saved choices, so a restarted app
  or a second device resumes without trusting an unrelated local draft.
- Both competition and random queue admission require the current section. Battle
  creation rechecks both players, including reservations created by an older client.

## Profile completion

The final answer and the 32-dimensional vector are committed in one transaction.
Completion retries return the existing result. Partial answers never create an
affinity vector. Matching and recommendation code receives neutral preferences
until the complete profile exists. The completion status remains durable even after
the existing raw-response retention policy purges completed-attempt answers.

The old local vectors are superseded, not relabeled as ACP-2 vectors. Old questions,
attempts and answers remain associated with their original version.

## Content and scoring

`The Intro Questions/Minduel_ACP-2_128_Dimensional_Affinity_Items_Candidate_v0.2.json`
is the source of all 128 stems and both alternatives, in original order: four items
for each of its 32 dimensions. API answer `-1` denotes option A and `+1` denotes B.
An item is reversed exactly when its `plusOption` is A. Each dimension is the mean
of its four signed responses, with values between -1 and +1. Higher is not better.

The provided file identifies itself as a research/pilot candidate. Its explicit
owner activation uses `acp2-mean-v1`; it is not falsely marked as independently
production-approved. The existing commercial approval indicator remains separate.

Only English wording was supplied. The Arabic interface therefore displays the
English presentation questions with an English-content notice; it does not substitute
the old synthetic Arabic questions or silently invent translated alternatives.

All 32 supplied SVG artworks are converted to Android vector resources, preserving
their original paths and fills. `assessment-dimension-icons.json` records the
explicit mapping. Some original filenames use the older dimension terminology;
the displayed labels and scoring always use the supplied ACP-2 definitions.

The results page displays all 32 dimensions and their corresponding artwork.
The owner subsequently requested the UI-11 design and approved rewriting the
paired alternatives as Yes/No questions. `AssessmentYesNoPrompts` contains 128
presentation rewrites bound to the immutable ACP-2 version UUID and original order.
Yes always expresses original option B; No expresses A, preserving each reverse
key and all previously saved answers. Each rewrite retains the original comparison
where needed; the published source pack and migration are unchanged. Unknown packs
fall back to their actual alternatives rather than inheriting unrelated rewrites.

The question screen uses the existing microphone, swipe-deck artwork and Minduel
logo, blue handwritten text, a rounded diamond, soft shadows and red/green circular
No/Yes controls. Progress is relative to the current eight-question section. All
32 dimension icons remain available, with the current one beside the header.
Physical left is No and physical right is Yes, including under RTL layout. The
gesture detector is outside the rotated card, so rotation cannot change swipe
direction. Short/cancelled drags do not answer; saving disables input; failed saves
retain the current question for a durable retry. Back navigation stays within the
current section. Question text wraps to the diamond's available width on each line,
preserving every word. Short viewports and enlarged text can scroll vertically;
large accessibility text uses an expanded rounded card to retain readability.

## Reproduction and verification

`scripts/import_intro_assessment.py` generated migration V171, the packaged source
JSON and the vector resources. Do not regenerate an already applied migration with
changed source content; publish a new version and migration instead.

`IncrementalAssessmentWorkflowTest` exercises all sixteen sections, durable retry,
server resume, future-item rejection, revision conflicts, final-only vector
publication, all 32 positive scoring directions, and post-retention completion.
`tests/contracts/test_incremental_assessment.py` checks source fidelity, all icon
paths and the public batch/resume contract.


On-device `AssessmentQuestionDesignTest` uses synthetic Compose state and does not
modify the signed-in user's answers. It checks both physical swipe directions,
button answers, saving-state suppression, short/cancelled gestures and RTL. It also
checks the longest prompt at twice the normal font scale and captures screenshots
for visual review. The 19 assessment unit tests and all three device tests passed
on the connected Moto g41; strict dependency verification remained enabled.

Device verification uncovered an Android packaging issue: AGP could resolve a JVM
library's classes-directory runtime variant before Kotlin output existed and cache
an empty dex transform. The app compiled but crashed on missing core model classes.
The Kotlin library convention now publishes its task-backed JAR to runtime consumers
while retaining compile variants. The APK's actual dex definitions were checked
for required model, common, app and assessment classes before installation.

The local live API verification passed all 128 original items, all sixteen batch
boundaries, owner isolation, concurrent durable retries, final vector publication,
32 scoring directions and 32 summary dimensions. It used synthetic accounts and
simulated completed battles in PostgreSQL; it did not play sixteen phone games.
Real queue admission was checked before/after the first section and cancelled.

Completion fixes map the required vector language/calibration provenance columns
and bind retention job instants as JDBC timestamps. Targeted regression tests cover
both, and queue denial returns the public 403 error rather than an internal 500.
