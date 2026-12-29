package com.example.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Exact slider-crank geometry constants and real-time kinematic solver.
 * All 3D meshes and particles derive their coordinates from this single source of truth
 * so every moving part remains strictly synchronized with zero floating gaps.
 */
object EngineGeometry {
    // Primary axes:
    // Y = vertical cylinder bore axis (crank center at Y = 0)
    // X = side-to-side (connecting rod swings in XY plane)
    // Z = crankshaft axis (+Z = front timing chain, -Z = flywheel, clutch, gearbox)

    const val CRANK_RADIUS = 0.72f       // Stroke = 1.44
    const val ROD_LENGTH = 2.08f         // Connecting rod center-to-center

    // Derived vertical landmarks
    const val PIN_TDC_Y = CRANK_RADIUS + ROD_LENGTH          // 2.80
    const val PIN_BDC_Y = ROD_LENGTH - CRANK_RADIUS          // 1.36
    const val PISTON_CROWN_OFFSET = 0.48f                    // Crown above gudgeon pin
    const val PISTON_SKIRT_OFFSET = 0.52f                    // Skirt below gudgeon pin
    const val PISTON_CROWN_TDC_Y = PIN_TDC_Y + PISTON_CROWN_OFFSET  // 3.28
    const val PISTON_CROWN_BDC_Y = PIN_BDC_Y + PISTON_CROWN_OFFSET  // 1.84

    const val CLEARANCE_HEIGHT = 0.62f
    const val HEAD_DECK_Y = PISTON_CROWN_TDC_Y + CLEARANCE_HEIGHT   // 3.90
    const val HEAD_TOP_Y = 4.92f
    const val CAM_CENTER_Y = 5.48f

    const val BORE_RADIUS = 0.94f
    const val BARREL_OUTER_RADIUS = 1.18f
    const val BARREL_BOTTOM_Y = 1.12f
    const val BARREL_TOP_Y = HEAD_DECK_Y

    const val PISTON_RADIUS = 0.90f

    // Z positions along powertrain centerline
    const val TIMING_Z = 0.96f
    const val CRANK_FRONT_JOURNAL_Z = 0.48f
    const val CRANK_REAR_JOURNAL_Z = -0.48f
    const val FLYWHEEL_Z = -1.16f
    const val CLUTCH_ENGAGED_Z = -1.62f
    const val CLUTCH_DISENGAGED_Z = -2.04f
    const val GEARBOX_FRONT_Z = -2.55f
    const val GEARBOX_CENTER_Z = -3.12f
    const val GEARBOX_REAR_Z = -3.70f

    // Parallel gearbox output shaft offset
    const val OUTPUT_SHAFT_X = 1.46f
    const val OUTPUT_SHAFT_Y = -0.34f

    // Timing sprockets (exact 2:1 ratio)
    const val CRANK_SPROCKET_RADIUS = 0.40f
    const val CAM_SPROCKET_RADIUS = 0.80f

    // Valve offsets
    const val INLET_VALVE_X = -0.38f
    const val EXHAUST_VALVE_X = 0.38f
    const val VALVE_MAX_LIFT = 0.36f
}

data class KinematicState(
    val crankAngleDeg: Float,       // 0..720 for 4-stroke, 0..360 for 2-stroke
    val crankRad: Float,
    val camRad: Float,              // EXACT 0.5x crank speed
    val crankPinX: Float,
    val crankPinY: Float,
    val pistonPinY: Float,
    val pistonCrownY: Float,
    val pistonSkirtY: Float,
    val rodAngleRad: Float,         // Angle of rod in XY plane from vertical
    val inletValveLift: Float,      // 0..VALVE_MAX_LIFT
    val exhaustValveLift: Float,    // 0..VALVE_MAX_LIFT
    val sparkIntensity: Float,      // 0..1 bright flash at ignition
    val combustionIntensity: Float, // 0..1 flame expansion during power stroke
    val intakeIntensity: Float,     // 0..1 blue mist flow during intake
    val compressionIntensity: Float,// 0..1 pressure intensification
    val exhaustIntensity: Float,    // 0..1 smoke push during exhaust
    val strokePhase: StrokePhase,
    // 2-stroke port openings (0 = blocked by piston, 1 = fully uncovered)
    val twoStrokeExhaustOpen: Float,
    val twoStrokeTransferOpen: Float,
    val twoStrokeInletOpen: Float,
    val crankcasePressure: Float    // 0..1 for 2-stroke crankcase mist compression
)

object EngineKinematics {

    fun solve(crankAngleInputDeg: Float, engineType: EngineType): KinematicState {
        val cycleDeg = engineType.cycleDegrees
        val wrapped = ((crankAngleInputDeg % cycleDeg) + cycleDeg) % cycleDeg
        val crankRad = (wrapped * PI / 180.0).toFloat()

        // Crankpin orbits clockwise around Z axis: 0 deg = TDC (+Y)
        val crankPinX = EngineGeometry.CRANK_RADIUS * sin(crankRad)
        val crankPinY = EngineGeometry.CRANK_RADIUS * cos(crankRad)

        // Exact slider-crank vertical piston pin coordinate
        val horizontalSq = crankPinX * crankPinX
        val verticalSpan = sqrt(max(0.01f, EngineGeometry.ROD_LENGTH * EngineGeometry.ROD_LENGTH - horizontalSq))
        val pistonPinY = crankPinY + verticalSpan

        val pistonCrownY = pistonPinY + EngineGeometry.PISTON_CROWN_OFFSET
        val pistonSkirtY = pistonPinY - EngineGeometry.PISTON_SKIRT_OFFSET

        // Angle of connecting rod from +Y axis (rotates around Z so top stays on X=0, Y=pistonPinY)
        val rodAngleRad = kotlin.math.atan2(crankPinX, pistonPinY - crankPinY)

        // Exact 2:1 camshaft angle
        val camRad = crankRad * 0.5f

        var inletLift = 0f
        var exhaustLift = 0f
        var spark = 0f
        var combustion = 0f
        var intake = 0f
        var compression = 0f
        var exhaust = 0f
        var tsExhaustOpen = 0f
        var tsTransferOpen = 0f
        var tsInletOpen = 0f
        var crankcaseP = 0f
        val phase: StrokePhase

        if (engineType == EngineType.FOUR_STROKE) {
            phase = when {
                wrapped < 180f -> StrokePhase.INTAKE
                wrapped < 360f -> StrokePhase.COMPRESSION
                wrapped < 540f -> StrokePhase.POWER
                else -> StrokePhase.EXHAUST
            }

            // Inlet valve opens cleanly during 0°..180°
            if (wrapped in 0f..188f) {
                val t = (wrapped / 188f).coerceIn(0f, 1f)
                inletLift = EngineGeometry.VALVE_MAX_LIFT * sin(t * PI.toFloat()).let { it * it.coerceAtLeast(0f) }
                intake = sin(t * PI.toFloat())
            }

            // Compression intensity builds 180°..360°
            if (wrapped in 180f..360f) {
                compression = ((wrapped - 180f) / 180f).coerceIn(0f, 1f)
            }

            // Spark plug fires vividly near TDC ignition (348°..378°)
            if (wrapped in 348f..378f) {
                val norm = 1f - kotlin.math.abs(wrapped - 360f) / 18f
                spark = norm.coerceIn(0f, 1f)
            }

            // Combustion flame expands during Power stroke (358°..525°)
            if (wrapped in 358f..528f) {
                val t = (wrapped - 358f) / 170f
                combustion = (1f - t * t).coerceIn(0f, 1f)
            }

            // Exhaust valve opens during 532°..720°
            if (wrapped in 532f..720f) {
                val t = ((wrapped - 532f) / 188f).coerceIn(0f, 1f)
                exhaustLift = EngineGeometry.VALVE_MAX_LIFT * sin(t * PI.toFloat())
                exhaust = sin(t * PI.toFloat())
            }
        } else {
            // 2-STROKE: fires every 360°!
            phase = if (wrapped < 180f) {
                StrokePhase.TWO_STROKE_POWER_EXHAUST
            } else {
                StrokePhase.TWO_STROKE_INTAKE_COMPRESS
            }

            // Spark fires near TDC (346°..360° and 0°..18°)
            val distFromTdc = if (wrapped > 180f) 360f - wrapped else wrapped
            if (distFromTdc < 16f) {
                spark = (1f - distFromTdc / 16f).coerceIn(0f, 1f)
            }

            // Power flame expands 0°..128°
            if (wrapped in 0f..135f) {
                val t = wrapped / 135f
                combustion = (1f - t * t * 0.9f).coerceIn(0f, 1f)
            }

            // Exhaust port uncovered when piston crown drops below Y = 2.48
            val exhaustPortTopY = 2.50f
            val exhaustPortHeight = 0.44f
            tsExhaustOpen = ((exhaustPortTopY - pistonCrownY) / exhaustPortHeight).coerceIn(0f, 1f)
            exhaust = tsExhaustOpen

            // Transfer port uncovered slightly after exhaust (crown below Y = 2.28)
            val transferPortTopY = 2.30f
            val transferPortHeight = 0.38f
            tsTransferOpen = ((transferPortTopY - pistonCrownY) / transferPortHeight).coerceIn(0f, 1f)
            intake = tsTransferOpen

            // Inlet port uncovered by piston skirt rising near TDC (skirt above Y = 1.62)
            val inletPortBottomY = 1.60f
            tsInletOpen = ((pistonSkirtY - inletPortBottomY) / 0.45f).coerceIn(0f, 1f)

            // Crankcase compression builds as piston travels DOWN toward BDC
            crankcaseP = ((EngineGeometry.PISTON_CROWN_TDC_Y - pistonCrownY) /
                (EngineGeometry.PISTON_CROWN_TDC_Y - EngineGeometry.PISTON_CROWN_BDC_Y)).coerceIn(0f, 1f)

            // Upper chamber compression builds 180°..360°
            if (wrapped > 195f) {
                compression = ((wrapped - 195f) / 165f).coerceIn(0f, 1f)
            }
        }

        return KinematicState(
            crankAngleDeg = wrapped,
            crankRad = crankRad,
            camRad = camRad,
            crankPinX = crankPinX,
            crankPinY = crankPinY,
            pistonPinY = pistonPinY,
            pistonCrownY = pistonCrownY,
            pistonSkirtY = pistonSkirtY,
            rodAngleRad = rodAngleRad,
            inletValveLift = inletLift,
            exhaustValveLift = exhaustLift,
            sparkIntensity = spark,
            combustionIntensity = combustion,
            intakeIntensity = intake,
            compressionIntensity = compression,
            exhaustIntensity = exhaust,
            strokePhase = phase,
            twoStrokeExhaustOpen = tsExhaustOpen,
            twoStrokeTransferOpen = tsTransferOpen,
            twoStrokeInletOpen = tsInletOpen,
            crankcasePressure = crankcaseP
        )
    }

    /** Exact normalized piston travel 0 (BDC) to 1 (TDC) */
    fun pistonNormalized(pistonPinY: Float): Float =
        ((pistonPinY - EngineGeometry.PIN_BDC_Y) /
            (EngineGeometry.PIN_TDC_Y - EngineGeometry.PIN_BDC_Y)).coerceIn(0f, 1f)

    /** Smooth stroke jump targets for Step-by-Step Stroke button */
    fun nextStrokeAngle(currentDeg: Float, engineType: EngineType): Float {
        return if (engineType == EngineType.FOUR_STROKE) {
            when {
                currentDeg < 170f -> 185f   // Start of Compression
                currentDeg < 350f -> 360f   // Ignition TDC!
                currentDeg < 530f -> 545f   // Start of Exhaust
                else -> 12f                 // Start of Intake
            }
        } else {
            if (currentDeg < 170f) 188f else 4f
        }
    }
}
