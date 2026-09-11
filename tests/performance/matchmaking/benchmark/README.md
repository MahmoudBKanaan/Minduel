# Matchmaking JMH benchmarks (ticket 2242)

KB §30.5 / §11.5 — exact candidate ranking and approximate (pgvector-style) retrieval at:

| Eligible candidates |
|--------------------:|
| 100 |
| 1,000 |
| 10,000 |
| 100,000 |

Synthetic in-memory pools only. Pair with staging Postgres + `query_plan_capture.sql` for real HNSW plans.

```bash
mvn -f tests/performance/matchmaking/benchmark/pom.xml clean package
java -jar tests/performance/matchmaking/benchmark/target/benchmarks.jar
```
