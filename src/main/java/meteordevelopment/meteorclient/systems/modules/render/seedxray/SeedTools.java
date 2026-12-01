/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package meteordevelopment.meteorclient.systems.modules.render.seedxray;

import java.util.OptionalLong;

/** Pure helpers for the seed input and the seed check, kept free of game classes. */
public final class SeedTools {
    private SeedTools() {
    }

    /** Parses a seed the way the world creation screen does: a number is used as is, any other text is hashed. */
    public static OptionalLong parseSeed(String text) {
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return OptionalLong.empty();

        try {
            return OptionalLong.of(Long.parseLong(trimmed));
        } catch (NumberFormatException e) {
            return OptionalLong.of(trimmed.hashCode());
        }
    }

    public enum Status {
        /** Not enough exposed ores seen yet to say anything. */
        UNKNOWN,
        /** Most exposed ores the client can see were predicted. */
        LIKELY_MATCH,
        /** Some were predicted, but clearly fewer than expected. */
        DOUBTFUL,
        /** Almost none were predicted: wrong seed, wrong version, modified worldgen or a different dimension setup. */
        MISMATCH
    }

    /**
     * Result of comparing the ores the client can see (only ores next to air, which servers never hide) with the
     * simulation. The thresholds are heuristics that have not been calibrated on real worlds.
     */
    public record Calibration(int seen, int matched) {
        public static final int MIN_SAMPLES = 25;
        public static final double LIKELY_MATCH_RATIO = 0.70;
        public static final double DOUBTFUL_RATIO = 0.35;

        public double ratio() {
            return seen == 0 ? 0 : (double) matched / seen;
        }

        public Status status() {
            if (seen < MIN_SAMPLES) return Status.UNKNOWN;
            double ratio = ratio();
            if (ratio >= LIKELY_MATCH_RATIO) return Status.LIKELY_MATCH;
            if (ratio >= DOUBTFUL_RATIO) return Status.DOUBTFUL;
            return Status.MISMATCH;
        }

        public Calibration plus(Calibration other) {
            return new Calibration(seen + other.seen, matched + other.matched);
        }
    }
}
