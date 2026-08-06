# HTTP flood response

Owner: Backend On-call and Security On-call  
Tickets: 2163  
KB: §17.2–17.4, §18, §29

## Trigger and safety

Trigger on sustained 429/5xx growth, WAF bot alerts, request saturation, body/header rejection spikes
or database-pool pressure attributable to HTTP traffic. Do not weaken authentication, validation,
CSRF, CORS or error-safety controls to restore capacity.

## Containment

1. Declare and classify the incident; retain request-rate, method, route, status and saturation data.
2. Confirm method/path/content-type allow-lists, 64 KiB body limit, header limits and request timeout.
3. Tighten Cloud Armor bot/IP policy within approved bounds; keep public responses generic.
4. Apply account/device quotas and disable optional analytics and expensive assets first.
5. Pause new matching if active battles, account security or report/block are at risk.

## Validation and recovery

Use synthetic health and authenticated canaries to verify safe 429/4xx rejection, bounded threads,
memory and database connections, unchanged durable state and recovery after the flood stops.
Gradually restore quotas and switches only after a quiet observation window.

## Evidence

Record incident ID, WAF rule revisions, sampled redacted logs, saturation graphs, integrity queries,
cost, recovery time, approvals and follow-up defects.
