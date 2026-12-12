package io.github.lcbasu.peek.net

/** Wall-clock milliseconds, injectable so caches, ages and countdowns are testable. */
fun interface Clock {
    fun nowMillis(): Long

    companion object {
        val SYSTEM = Clock { System.currentTimeMillis() }
    }
}
