package com.minduel.perf.matchmaking;

import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.infra.Blackhole;

/**
 * Simulated pgvector/HNSW shortlist + exact re-rank (ticket 2242 / KB §11.5 / §30.5).
 * Represents approximate candidate retrieval cost curve at the same scale points.
 * Production uses {@code vector_cosine_ops} HNSW; this microbench isolates algorithm cost
 * without requiring a live Postgres+pgvector node (pair with query_plan_capture.sql for plans).
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 2, time = 1)
@Measurement(iterations = 3, time = 1)
@Fork(1)
@State(Scope.Benchmark)
public class PgvectorCandidateRetrievalBenchmark {

    @Param({"100", "1000", "10000", "100000"})
    public int candidates;

    /** Shortlist size after ANN (typical operational top-K before exact filters). */
    @Param({"32", "64"})
    public int shortlistK;

    private CandidatePool pool;
    private double[] seekerValues;
    private double[] seekerConf;

    @Setup(Level.Trial)
    public void setup() {
        pool = new CandidatePool(candidates, 99L);
        seekerValues = VectorMath.valuesFor(11L);
        seekerConf = VectorMath.confidenceFor(11L);
    }

    @Benchmark
    public void annShortlistThenExactRerank(Blackhole bh) {
        bh.consume(pool.annThenExactBest(seekerValues, seekerConf, shortlistK));
    }
}
