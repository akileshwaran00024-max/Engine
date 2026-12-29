package com.example

import com.example.engine.EngineGeometry
import com.example.engine.EngineKinematics
import com.example.engine.EngineType
import com.example.engine.StrokePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class EngineKinematicsTest {
    @Test
    fun sliderCrankMaintainsExactConnectingRodLength() {
        for (angle in 0..720 step 15) {
            val st = EngineKinematics.solve(angle.toFloat(), EngineType.FOUR_STROKE)
            val dist = hypot(0f - st.crankPinX, st.pistonPinY - st.crankPinY)
            assertEquals(EngineGeometry.ROD_LENGTH, dist, 0.001f)
            assertEquals(st.crankRad * 0.5f, st.camRad, 0.0001f)
        }
    }

    @Test
    fun fourStrokePhasesAndSparkTimingAreExact() {
        assertEquals(StrokePhase.INTAKE, EngineKinematics.solve(60f, EngineType.FOUR_STROKE).strokePhase)
        assertEquals(StrokePhase.COMPRESSION, EngineKinematics.solve(240f, EngineType.FOUR_STROKE).strokePhase)
        assertEquals(StrokePhase.POWER, EngineKinematics.solve(420f, EngineType.FOUR_STROKE).strokePhase)
        assertEquals(StrokePhase.EXHAUST, EngineKinematics.solve(620f, EngineType.FOUR_STROKE).strokePhase)

        val intakeState = EngineKinematics.solve(90f, EngineType.FOUR_STROKE)
        assertTrue(intakeState.inletValveLift > 0.2f)
        assertEquals(0f, intakeState.exhaustValveLift, 0.001f)

        val ignitionState = EngineKinematics.solve(360f, EngineType.FOUR_STROKE)
        assertTrue(ignitionState.sparkIntensity > 0.9f)

        val exhaustState = EngineKinematics.solve(630f, EngineType.FOUR_STROKE)
        assertTrue(exhaustState.exhaustValveLift > 0.2f)
        assertEquals(0f, exhaustState.inletValveLift, 0.001f)
    }

    @Test
    fun twoStrokeFiresEveryRevolutionAndUncoversPorts() {
        val tdc = EngineKinematics.solve(0f, EngineType.TWO_STROKE)
        assertTrue(tdc.sparkIntensity > 0.9f)
        assertEquals(0f, tdc.twoStrokeExhaustOpen, 0.001f)

        val bdc = EngineKinematics.solve(180f, EngineType.TWO_STROKE)
        assertTrue(bdc.twoStrokeExhaustOpen > 0.9f)
        assertTrue(bdc.twoStrokeTransferOpen > 0.9f)
        assertTrue(bdc.crankcasePressure > 0.9f)
    }
}
