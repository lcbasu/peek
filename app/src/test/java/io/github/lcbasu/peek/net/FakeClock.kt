package io.github.lcbasu.peek.net

class FakeClock(
    var now: Long = 1_000_000L,
) : Clock {
    override fun nowMillis(): Long = now

    fun advance(millis: Long) {
        now += millis
    }
}
