package com.example.engine

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.SparkElectricColor
import com.example.ui.theme.StrokeCompressionColor
import com.example.ui.theme.StrokeExhaustColor
import com.example.ui.theme.StrokeIntakeColor
import com.example.ui.theme.StrokePowerColor
import com.example.ui.theme.StudioTertiary

enum class EngineType(val label: String, val cycleDegrees: Float, val subtitle: String) {
    FOUR_STROKE("4-Stroke", 720f, "2 Revolutions per Power Stroke"),
    TWO_STROKE("2-Stroke", 360f, "1 Revolution per Power Stroke")
}

enum class GearRatio(
    val label: String,
    val shortLabel: String,
    val ratio: Float,
    val description: String
) {
    NEUTRAL("Neutral", "N", 0f, "Disconnected — Engine spins freely"),
    FIRST("1st Gear", "1", 2.8f, "High torque, slowest output speed"),
    SECOND("2nd Gear", "2", 1.65f, "Balanced acceleration & speed"),
    THIRD("3rd Gear", "3", 1.0f, "Direct drive — fastest output speed")
}

enum class StudioTab(val label: String) {
    CONTROLS("Studio"),
    COMPARE("Compare"),
    PARTS("Parts")
}

enum class StrokePhase(
    val title: String,
    val shortTitle: String,
    val simpleSummary: String,
    val color: Color,
    val angleRange: String
) {
    // 4-Stroke phases
    INTAKE(
        title = "1. Intake",
        shortTitle = "Intake",
        simpleSummary = "Inlet valve opens. Piston moves down, sucking in cool blue air-fuel mist.",
        color = StrokeIntakeColor,
        angleRange = "0°–180°"
    ),
    COMPRESSION(
        title = "2. Compression",
        shortTitle = "Compress",
        simpleSummary = "Both valves close. Piston rises and squeezes the mixture tightly.",
        color = StrokeCompressionColor,
        angleRange = "180°–360°"
    ),
    POWER(
        title = "3. Power (Ignition)",
        shortTitle = "Power",
        simpleSummary = "Spark fires! Burning gas explodes and blasts the piston downward.",
        color = StrokePowerColor,
        angleRange = "360°–540°"
    ),
    EXHAUST(
        title = "4. Exhaust",
        shortTitle = "Exhaust",
        simpleSummary = "Exhaust valve opens. Rising piston pushes grey smoke out.",
        color = StrokeExhaustColor,
        angleRange = "540°–720°"
    ),

    // 2-Stroke phases
    TWO_STROKE_POWER_EXHAUST(
        title = "1. Power + Exhaust",
        shortTitle = "Power/Exh",
        simpleSummary = "Spark fires & pushes piston down, uncovering exhaust & transfer ports while pre-compressing crankcase air.",
        color = StrokePowerColor,
        angleRange = "0°–180°"
    ),
    TWO_STROKE_INTAKE_COMPRESS(
        title = "2. Transfer + Compress",
        shortTitle = "Fill/Comp",
        simpleSummary = "Rising piston closes ports, squeezes fresh mix on top, and sucks new air-fuel into the crankcase below.",
        color = StrokeIntakeColor,
        angleRange = "180°–360°"
    )
}

enum class EnginePartId(
    val displayName: String,
    val shortName: String,
    val category: String,
    val fourStrokeOnly: Boolean = false,
    val twoStrokeOnly: Boolean = false,
    val accentColor: Color = StrokeIntakeColor
) {
    SPARK_PLUG("Spark Plug", "Spark Plug", "Ignition", accentColor = SparkElectricColor),
    CYLINDER_HEAD("Cylinder Head", "Head", "Structure", accentColor = Color(0xFFCBD5E1)),
    CYLINDER_BARREL("Cylinder Barrel", "Barrel", "Structure", accentColor = Color(0xFF94A3B8)),
    PISTON("Piston", "Piston", "Moving Core", accentColor = Color(0xFFE2E8F0)),
    PISTON_RINGS("Piston Rings", "Rings", "Sealing", accentColor = Color(0xFF38BDF8)),
    CONNECTING_ROD("Connecting Rod", "Con-Rod", "Moving Core", accentColor = Color(0xFFF59E0B)),
    CRANKSHAFT("Crankshaft", "Crankshaft", "Powertrain", accentColor = Color(0xFFFB923C)),
    INLET_VALVE("Inlet Valve", "Inlet Valve", "Valvetrain", fourStrokeOnly = true, accentColor = StrokeIntakeColor),
    EXHAUST_VALVE("Exhaust Valve", "Exhaust Valve", "Valvetrain", fourStrokeOnly = true, accentColor = Color(0xFF94A3B8)),
    CAMSHAFT("Camshaft", "Camshaft", "Valvetrain", fourStrokeOnly = true, accentColor = Color(0xFFA78BFA)),
    TIMING_CHAIN("Timing Chain & Sprockets", "Timing Chain", "Valvetrain", fourStrokeOnly = true, accentColor = Color(0xFFFBBF24)),
    PORTS("Cylinder Ports", "Ports", "2-Stroke Flow", twoStrokeOnly = true, accentColor = StrokeIntakeColor),
    FLYWHEEL("Flywheel", "Flywheel", "Powertrain", accentColor = Color(0xFF60A5FA)),
    CLUTCH("Clutch Assembly", "Clutch", "Drivetrain", accentColor = StudioTertiary),
    GEARBOX("Gear Assembly (Gearbox)", "Gearbox", "Drivetrain", accentColor = Color(0xFF34D399)),
}

data class EnginePartInfo(
    val id: EnginePartId,
    val looksLike: String,
    val whatItDoes: String,
    val connectsTo: String,
    val tip: String
)

data class PowerFlowStep(
    val index: Int,
    val title: String,
    val shortLabel: String,
    val partId: EnginePartId,
    val description: String,
    val color: Color
)

data class ComparisonRow(
    val topic: String,
    val fourStroke: String,
    val twoStroke: String,
    val beginnerNote: String
)

object EngineCatalog {
    val parts: List<EnginePartInfo> = listOf(
        EnginePartInfo(
            id = EnginePartId.SPARK_PLUG,
            looksLike = "A ribbed white ceramic tube with a metal tip poking into the top of the cylinder.",
            whatItDoes = "Acts like a tiny controlled lightning bolt. It flashes an electric spark right when the fuel is squeezed tightest to start the burn.",
            connectsTo = "Screws tightly into the Cylinder Head and fires directly into the combustion space above the Piston.",
            tip = "Watch closely at 360° (4-Stroke) or 0° (2-Stroke) for the bright yellow spark!"
        ),
        EnginePartInfo(
            id = EnginePartId.CYLINDER_HEAD,
            looksLike = "The thick machined metal lid bolted straight onto the top of the cylinder barrel.",
            whatItDoes = "Seals the top of the engine like a pressure-cooker lid so exploding gases push the piston down instead of escaping.",
            connectsTo = "Sits on top of the Cylinder Barrel and holds the Spark Plug (plus Valves and Camshaft in 4-Stroke engines).",
            tip = "Switch to 2-Stroke mode to see how much simpler the Cylinder Head becomes without valves!"
        ),
        EnginePartInfo(
            id = EnginePartId.CYLINDER_BARREL,
            looksLike = "A hollow metal tube wrapped with cooling fins so air can carry away heat.",
            whatItDoes = "Acts as the smooth track that guides the piston straight up and down and holds the hot burning gas.",
            connectsTo = "Supports the Cylinder Head above and sits over the Crankcase and Crankshaft below.",
            tip = "Toggle Transparent / Cutaway view to look right through the barrel walls."
        ),
        EnginePartInfo(
            id = EnginePartId.PISTON,
            looksLike = "A sturdy silver cylindrical cup moving smoothly up and down like a bicycle pump plunger.",
            whatItDoes = "Squeezes the air-fuel mix, catches the force of the explosion, and pushes exhaust smoke out.",
            connectsTo = "Carries the Piston Rings around its rim and links to the Connecting Rod through a steel gudgeon pin.",
            tip = "Its highest point is TDC (Top Dead Center) and lowest point is BDC (Bottom Dead Center)."
        ),
        EnginePartInfo(
            id = EnginePartId.PISTON_RINGS,
            looksLike = "Three thin split metal bands wrapped in grooves near the top of the piston (2 silver/cyan compression rings + 1 dark oil ring).",
            whatItDoes = "Acts like rubber wipers on a syringe. Top rings trap high-pressure gas inside; the bottom ring scrapes extra oil off the wall.",
            connectsTo = "Snapped into the grooves of the Piston and slide lightly against the inside wall of the Cylinder Barrel.",
            tip = "Use Exploded View to see the rings cleanly separated from the piston."
        ),
        EnginePartInfo(
            id = EnginePartId.CONNECTING_ROD,
            looksLike = "A strong dog-bone shaped steel beam with a small hole at the top and a big hole at the bottom.",
            whatItDoes = "Turns straight up-and-down pumping motion into spinning motion — just like your lower leg pushing bicycle pedals.",
            connectsTo = "Top end pins to the Piston; bottom end clamps around the Crankshaft's offset crankpin.",
            tip = "Notice how it swings left and right while the piston moves purely straight up and down."
        ),
        EnginePartInfo(
            id = EnginePartId.CRANKSHAFT,
            looksLike = "A chunky twisted steel axle with heavy half-moon counterweights.",
            whatItDoes = "Works like bicycle pedals. As the connecting rod pushes down, the offset pin forces the shaft to spin in a circle.",
            connectsTo = "Driven by the Connecting Rod, turns the front Timing Sprocket, and drives the rear Flywheel.",
            tip = "Counterweights balance the shaking force so the engine runs smoothly."
        ),
        EnginePartInfo(
            id = EnginePartId.INLET_VALVE,
            looksLike = "A blue-tinted metal mushroom stem with a coiled spring on top (left side).",
            whatItDoes = "Works like a trapdoor that swings open only during the Intake stroke to let fresh air-fuel mist rush in.",
            connectsTo = "Sits inside the Cylinder Head and is pushed open from above by the spinning Camshaft.",
            tip = "Watch the valve spring compress when opened and snap the valve tightly shut afterward."
        ),
        EnginePartInfo(
            id = EnginePartId.EXHAUST_VALVE,
            looksLike = "A grey-silver mushroom stem with a coiled spring on top (right side).",
            whatItDoes = "Opens only during the Exhaust stroke so burned grey smoke gets pushed out before the next cycle starts.",
            connectsTo = "Sits inside the Cylinder Head and is pushed open by the right-side Camshaft lobe.",
            tip = "Notice both valves stay tightly shut during Compression and Power strokes."
        ),
        EnginePartInfo(
            id = EnginePartId.CAMSHAFT,
            looksLike = "A spinning steel rod across the top of the engine carrying two egg-shaped bumps (cam lobes).",
            whatItDoes = "The engine's mechanical conductor. Each egg-shaped bump pushes a valve open at the exact right split second.",
            connectsTo = "Driven by the Timing Chain from the Crankshaft and pushes down on both Valves.",
            tip = "The Camshaft turns at EXACTLY HALF the speed of the Crankshaft (1 turn per 2 crank turns)."
        ),
        EnginePartInfo(
            id = EnginePartId.TIMING_CHAIN,
            looksLike = "A looping brass-and-steel chain wrapping around a small lower gear and a big upper gear.",
            whatItDoes = "Keeps the piston and valves perfectly in sync so the piston never slams into an open valve.",
            connectsTo = "Links the small Crankshaft sprocket (1×) to the double-sized Camshaft sprocket (2× teeth = half speed).",
            tip = "Count the turns: when the small lower gear spins twice, the upper gear spins exactly once!"
        ),
        EnginePartInfo(
            id = EnginePartId.PORTS,
            looksLike = "Three color-coded window tunnels built directly into the 2-Stroke cylinder walls.",
            whatItDoes = "Replace heavy valves! As the piston slides up and down, its skirt uncovers and covers the Inlet, Transfer, and Exhaust holes automatically.",
            connectsTo = "Cut directly through the Cylinder Barrel walls linking the carburetor, crankcase, chamber, and exhaust pipe.",
            tip = "Blue = Inlet (into crankcase), Cyan = Transfer (up to chamber), Grey = Exhaust (out)."
        ),
        EnginePartInfo(
            id = EnginePartId.FLYWHEEL,
            looksLike = "A heavy spoked steel wheel mounted on the back end of the crankshaft.",
            whatItDoes = "Stores spinning momentum like a heavy playground merry-go-round. It keeps the engine spinning smoothly between explosions.",
            connectsTo = "Bolted firmly to the rear of the Crankshaft and passes spin to the Clutch plate.",
            tip = "Without a flywheel, a single-cylinder engine would stall right after each power push."
        ),
        EnginePartInfo(
            id = EnginePartId.CLUTCH,
            looksLike = "A green-rimmed friction disc and pressure plate facing the flywheel.",
            whatItDoes = "Works like a mechanical light switch for power. Engaged = locked to the flywheel; Disengaged = pulls away so the gearbox stops safely.",
            connectsTo = "Sandwiched between the spinning Flywheel and the Gearbox input shaft.",
            tip = "Tap 'Disengage Clutch' in Controls to physically watch the plate slide apart!"
        ),
        EnginePartInfo(
            id = EnginePartId.GEARBOX,
            looksLike = "Two parallel shafts fitted with meshing toothed gears of different sizes.",
            whatItDoes = "Trades speed for strength. 1st gear uses a small gear driving a big one (strong push); 3rd gear matches sizes for high speed.",
            connectsTo = "Takes spinning power from the Clutch and sends it out through the output shaft toward the wheels.",
            tip = "Switch between N, 1st, 2nd, and 3rd gear and watch the output shaft speed change instantly!"
        ),
    )

    fun infoFor(id: EnginePartId): EnginePartInfo =
        parts.first { it.id == id }

    val powerFlowSteps: List<PowerFlowStep> = listOf(
        PowerFlowStep(0, "Combustion", "Flame", EnginePartId.SPARK_PLUG, "Spark ignites compressed air-fuel mix, creating huge pressure.", StrokePowerColor),
        PowerFlowStep(1, "Piston", "Piston", EnginePartId.PISTON, "Expanding hot gas pushes the piston straight down.", Color(0xFFE2E8F0)),
        PowerFlowStep(2, "Connecting Rod", "Con-Rod", EnginePartId.CONNECTING_ROD, "Transfers straight downward push into angled rotary leverage.", Color(0xFFF59E0B)),
        PowerFlowStep(3, "Crankshaft", "Crank", EnginePartId.CRANKSHAFT, "Converts back-and-forth thrust into continuous spinning.", StrokePowerColor),
        PowerFlowStep(4, "Flywheel", "Flywheel", EnginePartId.FLYWHEEL, "Smooths out pulses and keeps momentum between firings.", Color(0xFF60A5FA)),
        PowerFlowStep(5, "Clutch", "Clutch", EnginePartId.CLUTCH, "Smoothly connects or disconnects power from the drivetrain.", StudioTertiary),
        PowerFlowStep(6, "Gearbox", "Gears", EnginePartId.GEARBOX, "Adjusts torque and speed before sending spin to the wheels.", Color(0xFF34D399)),
    )

    val comparisons: List<ComparisonRow> = listOf(
        ComparisonRow(
            topic = "Strokes per Power Cycle",
            fourStroke = "4 strokes (2 full crank spins = 720°)",
            twoStroke = "2 strokes (1 crank spin = 360°)",
            beginnerNote = "A 2-stroke fires twice as often at the same RPM."
        ),
        ComparisonRow(
            topic = "Valves vs. Ports",
            fourStroke = "Uses Inlet/Exhaust valves, camshaft & timing chain.",
            twoStroke = "No valves! Uses simple wall ports opened by the piston.",
            beginnerNote = "Fewer moving parts makes 2-strokes much lighter and simpler."
        ),
        ComparisonRow(
            topic = "Power Delivery",
            fourStroke = "Smoother, quieter, great torque over wide speeds.",
            twoStroke = "Punchier & lighter — more power for its size.",
            beginnerNote = "That's why dirt bikes, chainsaws & leaf blowers love 2-strokes."
        ),
        ComparisonRow(
            topic = "Fuel Efficiency",
            fourStroke = "High — valves keep fresh fuel cleanly separated.",
            twoStroke = "Lower — some fresh fuel can slip out the exhaust port.",
            beginnerNote = "Cars and daily motorcycles almost always use 4-stroke."
        ),
        ComparisonRow(
            topic = "Lubrication",
            fourStroke = "Separate oil sump pumps clean oil around moving parts.",
            twoStroke = "Oil is mixed straight into the gasoline/petrol.",
            beginnerNote = "2-strokes burn a tiny bit of oil, giving faint blue smoke."
        ),
        ComparisonRow(
            topic = "Engine Sound",
            fourStroke = "Deep, rhythmic 'thump-chug' (fires every 2 turns).",
            twoStroke = "Sharp, buzzy 'ring-ding!' (fires every 1 turn).",
            beginnerNote = "Turn on Sound and toggle 4-Stroke ↔ 2-Stroke to hear it!"
        )
    )
}
