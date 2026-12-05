package com.stackpad.app.domain.export

/** Decides where a tall picture is cut into several (pure, so it can be tested). */
object ImageSlices {
    /**
     * Cut positions from 0 to [total], each slice at most [maxHeight] tall. A cut goes at the start of a block
     * ([blockTops], ascending) when one lies in the second half of the slice, otherwise it is made at the limit.
     */
    fun cuts(total: Int, blockTops: List<Int>, maxHeight: Int): List<Int> {
        require(maxHeight > 0)
        val result = mutableListOf(0)
        var start = 0
        while (total - start > maxHeight) {
            val limit = start + maxHeight
            val betweenBlocks = blockTops.lastOrNull { it > start + maxHeight / 2 && it <= limit }
            val cut = betweenBlocks ?: limit
            result += cut
            start = cut
        }
        result += total
        return result
    }
}
