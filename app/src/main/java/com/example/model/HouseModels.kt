package com.example.model

import androidx.compose.ui.graphics.Color
import java.util.UUID

enum class AppTab(val labelEn: String, val labelHi: String) {
    STUDIO("2D Studio", "2D स्टूडियो"),
    QUICK("Auto Plan", "प्लान व इम्पोर्ट"),
    VIEW_3D("3D Model", "3D मॉडल"),
    ELEVATION("Elevation", "एलिवेशन"),
    REPORT("Report", "वास्तु व खर्च")
}

object StudioOfficeInfo {
    const val NAME = "Aura design"
    const val TAGLINE = "CREATIVE BUILDING DESIGN"
    const val ADDRESS_LINE_1 = "Opposite of Chanakya National Law University"
    const val ADDRESS_LINE_2 = "New Bengali Tola, Patna - 800001"
    const val FULL_ADDRESS = "Opposite of Chanakya National Law University, New Bengali Tola, Patna - 800001"
    const val MOBILE = "7903239874"
}

enum class ElevationViewMode(val key: String, val label: String) {
    FRONT("front", "Front"),
    REAR("rear", "Rear"),
    LEFT("left", "Left"),
    RIGHT("right", "Right"),
    SECTION_AA("sec_aa", "Sec A-A"),
    SECTION_BB("sec_bb", "Sec B-B"),
    SECTION_CC("sec_cc", "Sec C-C"),
    SECTION_DD("sec_dd", "Sec D-D")
}

enum class BlockSide(val key: String, val label: String) {
    NONE("none", "None"),
    BOTTOM("bottom", "Front (Bottom)"),
    TOP("top", "Back (Top)"),
    LEFT("left", "Left"),
    RIGHT("right", "Right");

    companion object {
        fun fromKey(key: String): BlockSide =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: NONE
    }
}

enum class Palette3D(val key: String, val label: String, val wallHex: Long, val wallDarkHex: Long, val trimHex: Long, val accentHex: Long) {
    LIGHT_BLUE("lightblue", "Light Blue & Concrete", 0xFFBFE3F7, 0xFF93C5FD, 0xFF475569, 0xFF38BDF8),
    CONCRETE("concrete", "Concrete Dusk", 0xFFCBD5E1, 0xFF94A3B8, 0xFF334155, 0xFFF59E0B),
    IVORY("ivory", "Warm Ivory", 0xFFFEF3C7, 0xFFFDE68A, 0xFF78716C, 0xFFD97706),
    SLATE("slate", "Modern Slate", 0xFF64748B, 0xFF475569, 0xFF1E293B, 0xFF38BDF8);

    companion object {
        fun fromKey(key: String): Palette3D =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: LIGHT_BLUE
    }
}

enum class StairPosition(val key: String, val label: String) {
    FRONT_LEFT("front-left", "Front Left (External)"),
    FRONT_RIGHT("front-right", "Front Right (External)"),
    MID_LEFT("mid-left", "Middle Left"),
    MID_RIGHT("mid-right", "Middle Right"),
    BACK_LEFT("back-left", "Back Left"),
    BACK_RIGHT("back-right", "Back Right")
}

data class BlockTypeSpec(
    val type: String,
    val label: String,
    val colorHex: Long,
    val defaultW: Float,
    val defaultH: Float
)

val BLOCK_CATALOG: List<BlockTypeSpec> = listOf(
    BlockTypeSpec("bedroom", "Bedroom", 0xFF3B82F6, 10f, 11f),
    BlockTypeSpec("master", "Master Bed", 0xFF2563EB, 12f, 12f),
    BlockTypeSpec("living", "Living Hall", 0xFF0EA5E9, 12f, 14f),
    BlockTypeSpec("kitchen", "Kitchen", 0xFFF97316, 8f, 10f),
    BlockTypeSpec("dining", "Dining", 0xFFEAB308, 9f, 10f),
    BlockTypeSpec("bath", "Bath / Toilet", 0xFF06B6D4, 5f, 7f),
    BlockTypeSpec("stair", "Staircase", 0xFFA855F7, 7f, 11f),
    BlockTypeSpec("parking", "Parking/Porch", 0xFF64748B, 10f, 14f),
    BlockTypeSpec("puja", "Puja Room", 0xFFF59E0B, 5f, 6f),
    BlockTypeSpec("balcony", "Balcony", 0xFF10B981, 10f, 4f),
    BlockTypeSpec("passage", "Passage", 0xFF14B8A6, 4f, 12f),
    BlockTypeSpec("shop", "Shop", 0xFFEC4899, 10f, 12f),
    BlockTypeSpec("office", "Study/Office", 0xFF6366F1, 9f, 10f),
    BlockTypeSpec("store", "Store Room", 0xFF84CC16, 6f, 6f),
    BlockTypeSpec("ots", "OTS / Duct", 0xFF94A3B8, 4f, 5f),
    BlockTypeSpec("column", "RCC Column", 0xFFEF4444, 1f, 1f),
    BlockTypeSpec("gate", "Main Gate", 0xFFFBBF24, 8f, 1f)
)

val COLOR_SWATCHES: List<Long> = listOf(
    0xFF3B82F6, 0xFF2563EB, 0xFF0EA5E9, 0xFF06B6D4,
    0xFF10B981, 0xFF84CC16, 0xFFEAB308, 0xFFF59E0B,
    0xFFF97316, 0xFFEF4444, 0xFFEC4899, 0xFFA855F7,
    0xFF6366F1, 0xFF64748B
)

data class CustomColumn(
    val id: String = "col_" + UUID.randomUUID().toString().take(6),
    val label: String = "C1",
    val x: Float,
    val y: Float,
    val widthIn: Float = 9.0f,
    val depthIn: Float = 12.0f,
    val isCustom: Boolean = false
)

data class RoomBlock(
    val id: String = "b_" + UUID.randomUUID().toString().take(8),
    val type: String,
    val label: String,
    val colorHex: Long,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val wallThickness: Float = 0.38f,
    val door: BlockSide = BlockSide.BOTTOM,
    val window: BlockSide = BlockSide.NONE,
    val locked: Boolean = false,
    val doorWidthFt: Float = 3.0f,
    val windowWidthFt: Float = 4.0f,
    val doorOffsetRatio: Float = 0.5f,
    val doorHeightFt: Float = 7.0f,
    val doorType: String = "single", // "single", "double", "sliding", "arch"
    val doorSwingIn: Boolean = true,
    val doorMirrored: Boolean = false,
    val stairType: String = "straight" // "straight" (1-way) or "two_way" (2-way dog-legged)
) {
    val color: Color get() = Color(colorHex)
    val areaSqFt: Float get() = w * h
    val wallThicknessInches: Float get() = wallThickness * 12f
}

data class HouseProject(
    val lang: String = "en",
    val unit: String = "ft",
    val plotW: Float = 20f,
    val plotL: Float = 40f,
    val facing: String = "East",
    val floors: Int = 2,
    val activeFloor: Int = 0,
    val blueprint: Boolean = true,
    val showVastu: Boolean = false,
    val snap: Float = 0.5f,
    val dusk3d: Boolean = true,
    val palette3d: Palette3D = Palette3D.LIGHT_BLUE,
    val elevDusk: Boolean = true,
    val elevPalette: Palette3D = Palette3D.LIGHT_BLUE,
    val ratePerSqft: Int = 1650,
    val floorBlocks: List<List<RoomBlock>> = listOf(emptyList(), emptyList(), emptyList(), emptyList()),
    val outerWallInches: Float = 9.0f,
    val innerWallInches: Float = 4.5f,
    val uniformInnerWalls: Boolean = true,
    val showFurniture: Boolean = true,
    val showDoorsWindows: Boolean = true,
    val showColumns: Boolean = true,
    val columnWidthIn: Float = 9.0f,
    val columnDepthIn: Float = 12.0f,
    val customColumns: List<CustomColumn> = emptyList(),
    val officeAddress: String = StudioOfficeInfo.FULL_ADDRESS,
    val officeMobile: String = StudioOfficeInfo.MOBILE
) {
    val currentBlocks: List<RoomBlock>
        get() = floorBlocks.getOrElse(activeFloor) { emptyList() }

    val plotAreaSqFt: Float
        get() = plotW * plotL

    val plotAreaGaj: Float
        get() = (plotW * plotL) / 9f

    fun blocksForFloor(floorIndex: Int): List<RoomBlock> {
        val list = floorBlocks.getOrNull(floorIndex)
        return if (!list.isNullOrEmpty()) list else floorBlocks.firstOrNull().orEmpty()
    }
}

data class PlotPreset(
    val title: String,
    val subtitle: String,
    val width: Float,
    val length: Float,
    val beds: Int = 2
)

val PLOT_PRESETS: List<PlotPreset> = listOf(
    PlotPreset("20 × 40 ft", "Standard 2BHK + Parking", 20f, 40f, 2),
    PlotPreset("12 × 40 ft", "Narrow 1BHK + Stair", 12f, 40f, 1),
    PlotPreset("50 × 7 ft", "Wide Shallow Strip", 50f, 7f, 2),
    PlotPreset("26 × 30 ft", "Compact Square 2BHK", 26f, 30f, 2),
    PlotPreset("30 × 50 ft", "3BHK Duplex Home", 30f, 50f, 3),
    PlotPreset("40 × 60 ft", "4BHK Luxury Villa", 40f, 60f, 4)
)

data class GenerationOptions(
    val stairPos: StairPosition = StairPosition.FRONT_RIGHT,
    val beds: Int = 2,
    val shop: Boolean = false,
    val parking: Boolean = true,
    val puja: Boolean = false,
    val ots: Boolean = false
)

fun formatDimension(ftVal: Float, unit: String): String {
    return if (unit == "m") {
        val meters = ftVal * 0.3048f
        String.format(java.util.Locale.US, "%.2fm", meters)
    } else {
        val rounded = kotlin.math.round(ftVal * 100f) / 100f
        if (rounded % 1f == 0f) "${rounded.toInt()}'"
        else String.format(java.util.Locale.US, "%.2f'", rounded).trimEnd('0').trimEnd('.') + "'"
    }
}

fun snapValue(value: Float, snap: Float): Float {
    if (snap <= 0f) return kotlin.math.round(value * 100f) / 100f
    return kotlin.math.round((kotlin.math.round(value / snap) * snap) * 100f) / 100f
}
