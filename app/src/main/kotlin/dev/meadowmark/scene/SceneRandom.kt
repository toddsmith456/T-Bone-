// SPDX-License-Identifier: MIT
package dev.meadowmark.scene

/**
 * Small deterministic PRNG (SplitMix64).
 *
 * Every procedural element in Meadowmark (hills, flowers, cloud lobes, stone
 * lumps) is generated from a seed, so the same note or the same screen size
 * always produces exactly the same art, frame after frame and launch after
 * launch. It is only ever used while building geometry, never while drawing.
 */
public class SceneRandom(seed: Long) {
    private var state: Long = seed

    public fun nextLong(): Long {
        state += -0x61c8864680b583ebL
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    /** Uniform in [0, 1). */
    public fun nextFloat(): Float = (nextLong() ushr 40).toFloat() / 16_777_216f

    /** Uniform in [from, until). */
    public fun range(from: Float, until: Float): Float = from + (until - from) * nextFloat()

    public companion object {
        /** Stable 64-bit seed from a string key (FNV-1a), e.g. a Nostr event id. */
        public fun seedOf(key: String): Long {
            var h = -0x340d631b7bdddcdbL
            for (ch in key) {
                h = h xor ch.code.toLong()
                h *= 0x100000001b3L
            }
            return h
        }
    }
}
