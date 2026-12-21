package com.futureold.worldgen.util;

import com.futureold.worldgen.logging.Logger;

/** Shim of 26.3's ProblemReporter; problems are just logged. */
public interface ProblemReporter {

    ProblemReporter DISCARDING = new ProblemReporter() {

        @Override
        public ProblemReporter forChild(final ProblemReporter.PathElement path) {
            return this;
        }

        @Override
        public void report(final ProblemReporter.Problem problem) {}
    };

    ProblemReporter forChild(ProblemReporter.PathElement path);

    void report(ProblemReporter.Problem problem);

    interface PathElement {

        String get();
    }

    interface Problem {

        String description();
    }

    class ScopedCollector implements ProblemReporter, AutoCloseable {

        private final Logger logger;

        public ScopedCollector(final Logger logger) {
            this.logger = logger;
        }

        @Override
        public ProblemReporter forChild(final ProblemReporter.PathElement path) {
            return this;
        }

        @Override
        public void report(final ProblemReporter.Problem problem) {
            this.logger.warn("{}", problem.description());
        }

        @Override
        public void close() {}
    }
}
