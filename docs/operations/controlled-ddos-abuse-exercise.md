# Controlled DDoS and abuse exercise

Status: `AWAITING_PROVIDER_APPROVAL`  
Ticket: 2164  
Production execution: prohibited

This document defines the pre-launch exercise; it is not evidence that the exercise occurred.

## Required approvals

- Named incident commander and test director
- Cloud, DNS/edge, LiveKit and TURN provider written approval as applicable
- Legal/privacy review of telemetry and test data
- Change window, source ranges, maximum traffic envelope and stop authority
- Non-production isolated project using synthetic accounts and data

## Scenarios

Run bounded network/edge, HTTP, WebSocket, queue, database, Redis, LiveKit, TURN, observability and
cost-abuse scenarios. Each scenario must define ramp, maximum concurrency/rate, duration, abort
thresholds and expected safe rejection.

## Mandatory stop conditions

Stop immediately for production routing, uncontrolled cost, safety/reporting degradation, data
integrity violation, unexpected personal data, provider request, loss of observability or breach of
the approved envelope.

## Required evidence

Record build/configuration, provider approval IDs, timestamps, topology, traffic shape, capacity,
p50/p95/p99, saturation, rejection behavior, cost, integrity queries, recovery time and defects.
Critical/high defects block launch and require remediation/retest.

## Closure

The exercise becomes complete only when the evidence record is marked `EXECUTED`, every required
approval is attached, integrity and recovery pass, costs are reviewed and the release gate owner
signs the outcome.
