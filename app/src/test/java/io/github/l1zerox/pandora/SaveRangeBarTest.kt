package io.github.l1zerox.pandora

import org.junit.Assert.*
import org.junit.Test

class SaveRangeBarTest {
    @Test fun draggingOffCenterPreservesTheGrabOffsetAndNeverCrosses() {
        val clip=SaveRangeBarSelection(20,80)
        val left=RangeGesture(clip,100,300,45f,24f)
        assertEquals(clip,left.move(45f))
        assertEquals(clip.copy(start=30),left.move(75f))
        assertEquals(clip.copy(start=79),left.move(310f))
        assertEquals(clip.copy(start=0),left.move(-50f))
        val right=RangeGesture(clip,100,300,250f,24f)
        assertEquals(clip.copy(end=70),right.move(220f))
        assertEquals(clip.copy(end=21),right.move(0f))
    }

    @Test fun overlappingGripsCanExpandToEitherSideAndStayLockedOnceChosen() {
        val clip=SaveRangeBarSelection(1800,1801)
        fun gesture()=RangeGesture(clip,3600,300,150f,24f)
        val left=gesture()
        assertEquals(clip.copy(start=1680),left.move(140f))
        assertEquals(clip,left.move(190f))
        assertEquals(clip.copy(end=1921),gesture().move(160f))
        assertEquals(clip.copy(start=600),RangeGesture(clip,3600,300,50f,24f).move(50f,true))
        val narrow=SaveRangeBarSelection(1800,1810)
        // Even when a selection is less than one pixel wide, its outer grips remain distinct.
        assertEquals(narrow.copy(start=1809),RangeGesture(narrow,3600,300,146f,24f).move(170f))
        assertEquals(narrow.copy(end=1801),RangeGesture(narrow,3600,300,155f,24f).move(140f))
    }

    @Test fun oneSecondAdjustmentClampsToVideoAndOppositeHandle() {
        val clip=SaveRangeBarSelection(0,1)
        for(first in listOf(false,true)) for(value in -2L..3L)
            assertEquals(clip,clip.adjust(first,value,1))
        val long=SaveRangeBarSelection(0,16_777_216)
        assertEquals(1L,long.adjust(true,1,long.end).start)
        assertEquals(16_777_215L,long.adjust(false,long.end-1,long.end).end)
    }

    @Test fun boundsIncludeFractionalLastSecondAndRejectUnknownOrUnsafeDurations() {
        assertEquals(264L,saveRangeBarMaximum(263.7))
        assertEquals(263L,saveRangeBarMaximum(263.0))
        assertEquals(1L,saveRangeBarMaximum(.2))
        for(value in listOf(null,0.0,-1.0,Double.NaN,Double.POSITIVE_INFINITY,16_777_217.0)) assertNull(saveRangeBarMaximum(value))
    }
    @Test fun referenceChoicesOnlyIncludeSelectedVideosWithKnownLength() {
        val v=Video("one","https://example.com/1","One",duration=60.0)
        assertEquals(listOf(v),saveRangeBarReferences(listOf(v,v.copy(key="two",selected=false),v.copy(key="three",duration=null))))
    }
    @Test fun deselectedQueueStillProvidesAReferenceWithoutChangingSelection() {
        val known=Video("one","https://example.com/1","One",duration=90.0,selected=false)
        val unknown=known.copy(key="two",duration=null)
        assertEquals(listOf(known),saveRangeBarReferences(listOf(unknown,known)))
        assertFalse(known.selected)
        assertEquals(listOf(unknown.copy(selected=true)),saveRangeBarCandidates(listOf(known,unknown.copy(selected=true))))
        assertTrue(saveRangeBarReferences(listOf(known,unknown.copy(selected=true))).isEmpty())
    }
    @Test fun timeFieldsMapToTheSameWholeSecondPositions() {
        assertEquals(SaveRangeBarSelection(30,90),saveRangeBarSelection("0:30","1:30",180))
        assertEquals(SaveRangeBarSelection(0,180),saveRangeBarSelection("","",180))
        assertEquals(SaveRangeBarSelection(30,180),saveRangeBarSelection("30","",180))
        assertEquals(SaveRangeBarSelection(30,60),saveRangeBarSelection("30","90",60))
    }
    @Test fun unfinishedOrOutOfBoundsTextAlwaysHasASafeBarProjection() {
        for((a,b) in listOf("1:" to "bad","-1" to "20","100" to "20","60" to "60","50" to "0")) {
            val value=saveRangeBarSelection(a,b,60)
            assertTrue(value.start >= 0 && value.end <= 60 && value.start < value.end)
        }
        assertEquals(SaveRangeBarSelection(0,1),saveRangeBarSelection("30","60",1))
    }
    @Test fun movementRoundsToSecondsAndStopsBeforeHandlesCross() {
        val previous=SaveRangeBarSelection(10,30)
        val left=RangeGesture(previous,60,600,100f,24f)
        val right=RangeGesture(previous,60,600,300f,24f)
        assertEquals(SaveRangeBarSelection(15,30),left.move(146f))
        assertEquals(SaveRangeBarSelection(29,30),left.move(300f))
        assertEquals(SaveRangeBarSelection(10,11),right.move(100f))
        assertEquals(SaveRangeBarSelection(0,30),left.move(-100f))
        assertEquals(SaveRangeBarSelection(10,60),right.move(1000f))
        assertEquals(previous,left.move(Float.NaN))
        assertEquals(previous,right.move(Float.POSITIVE_INFINITY))
    }
    @Test fun movingStartKeepsBlankEndButMovingEndSetsAnExplicitTime() {
        val previous=SaveRangeBarSelection(10,60)
        assertEquals("",SaveRangeBarSelection(20,60).endText(previous,""))
        assertEquals("0:40",SaveRangeBarSelection(10,40).endText(previous,""))
        assertEquals("1:00",SaveRangeBarSelection(20,60).endText(previous,"60"))
    }
    @Test fun barTimesRoundTripThroughTheExistingSaveRangeValidation() {
        val previous=SaveRangeBarSelection(0,3600)
        val first=RangeGesture(previous,3600,3600,0f,24f).move(89.7f)
        val selected=RangeGesture(first,3600,3600,3600f,24f).move(180.2f)
        val range=saveRangeFromInput(true,saveTimeText(selected.start),selected.endText(previous,"1:00:00"))
        assertEquals(SaveRange(true,90,180),range)
        assertEquals(ResolvedSaveRange(90.0,90.0),resolveSaveRange(range,3600.0))
    }
}
