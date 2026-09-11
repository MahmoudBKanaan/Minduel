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
 * Exact eligible-set ranking at launch scale points (ticket 2242 / KB §30.5 / §11.5).
 * Param sizes: 100, 1_000, 10_000, 100_000.
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 2, time = 1)
@Measurement(iterations = 3, time = 1)
@Fork(1)
@State(Scope.Benchmark)
public class ExactCandidateRankingBenchmark {

    /** Launch-critical eligible candidate cardinalities (KB §30.5). */
    @Param({"100", "1000", "10000", "100000"})
    public int candidates;

    private CandidatePool pool;
    private double[] seekerValues;
    private double[] seekerConf;

    @Setup(Level.Trial)
    public void setup() {
        pool = new CandidatePool(candidates, 42L);
        seekerValues = VectorMath.valuesFor(7L);
        seekerConf = VectorMath.confidenceFor(7L);
    }

    @Benchmark
    public void exactFullScanRank(Blackhole bh) {
        bh.consume(pool.exactBestIndex(seekerValues, seekerConf));
    }
}
