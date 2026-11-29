package com.jarvis.belgee

/** Fixed-size rolling PCM16 buffer. Keeps the tail of long utterances instead of silently truncating after 20 seconds. */
class PcmUtteranceBuffer(maxBytes: Int) {
    private val capacity = (maxBytes.coerceAtLeast(2) / 2) * 2
    private val data = ByteArray(capacity)
    private var writePosition = 0
    private var storedBytes = 0

    @Synchronized
    fun append(source: ByteArray, length: Int = source.size) {
        require(length in 0..source.size)
        // PCM16 samples are two bytes; discard a trailing half-sample if a read splits one.
        val count = length - (length % 2)
        if (count == 0) return
        if (count >= capacity) {
            val start = count - capacity
            source.copyInto(data, 0, start, start + capacity)
            writePosition = 0
            storedBytes = capacity
            return
        }
        val first = minOf(count, capacity - writePosition)
        source.copyInto(data, writePosition, 0, first)
        val remaining = count - first
        if (remaining > 0) source.copyInto(data, 0, first, first + remaining)
        writePosition = (writePosition + count) % capacity
        storedBytes = minOf(capacity, storedBytes + count)
    }

    @Synchronized
    fun snapshot(): ByteArray {
        if (storedBytes == 0) return ByteArray(0)
        val result = ByteArray(storedBytes)
        val start = (writePosition - storedBytes + capacity) % capacity
        val first = minOf(storedBytes, capacity - start)
        data.copyInto(result, 0, start, start + first)
        if (first < storedBytes) data.copyInto(result, first, 0, storedBytes - first)
        return result
    }

    @Synchronized
    fun clear() {
        writePosition = 0
        storedBytes = 0
    }

    @Synchronized
    fun size(): Int = storedBytes
}
