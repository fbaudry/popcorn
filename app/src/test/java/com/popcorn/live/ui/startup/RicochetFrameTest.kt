package com.popcorn.live.ui.startup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RicochetFrameTest {
    @Test
    fun grainBouncesOnEachOFromRightToLeftAndThenOnTheBucket() {
        val right = RicochetFrame(18.7f)
        assertTrue(right.grainX in 527f..561f)
        assertEquals(83f + right.secondOOffset, right.grainY + 16f, 1f)
        assertTrue(right.secondOOffset > 0f)
        assertEquals(0f, right.firstOOffset, 0f)

        val left = RicochetFrame(42.7f)
        assertTrue(left.grainX in 301f..335f)
        assertEquals(83f + left.firstOOffset, left.grainY + 16f, 1f)
        assertTrue(left.firstOOffset > 0f)
        assertEquals(0f, left.secondOOffset, 0f)

        val bucket = RicochetFrame(64.7f)
        assertTrue(bucket.grainX in 73f..115f)
        assertTrue(bucket.bucketImpulse > 0f)
        assertTrue(RicochetFrame(30f).grainY < minOf(right.grainY, left.grainY))
        assertTrue(RicochetFrame(55f).grainY < minOf(left.grainY, bucket.grainY))
    }

    @Test
    fun grainSettlesInsideTheBucketBeforeSwitchingBackToTheWholeLogo() {
        val pose = RicochetFrame(78.99f)
        // The complete grain must be hidden by the pile, including its upper edge.
        assertTrue(pose.grainX in 75f..110f)
        assertTrue(pose.grainY in 48f..65f)
        assertEquals(0f, pose.firstOOffset, 0f)
        assertEquals(0f, pose.secondOOffset, 0f)
        assertEquals(0f, pose.bucketImpulse, 0f)
    }
}
