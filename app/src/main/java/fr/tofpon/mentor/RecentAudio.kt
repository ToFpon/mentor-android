package fr.tofpon.mentor

/** Bounded PCM history for replaying the words immediately after the wake word. */
class RecentAudio(private val capacity: Int) {
    private val samples = ShortArray(capacity)
    private var next = 0
    private var size = 0

    fun append(input: ShortArray, count: Int) {
        require(count in 0..minOf(capacity, input.size))
        val first = minOf(count, capacity - next)
        input.copyInto(samples, next, 0, first)
        input.copyInto(samples, 0, first, count)
        next = (next + count) % capacity
        size = minOf(capacity, size + count)
    }

    fun snapshot(): ShortArray {
        val start = (next - size + capacity) % capacity
        val first = minOf(size, capacity - start)
        val output = ShortArray(size)
        samples.copyInto(output, 0, start, start + first)
        samples.copyInto(output, first, 0, size - first)
        return output
    }

    fun clear() {
        samples.fill(0)
        next = 0
        size = 0
    }
}
