package com.example.model

import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

object PlanGenerator {

    private fun snap(v: Float): Float = max(1f, round(v * 2f) / 2f)
    private fun round2(v: Float): Float = round(v * 100f) / 100f

    fun generateDefaultPlan(
        plotW: Float,
        plotL: Float,
        opts: GenerationOptions = GenerationOptions(),
        outerWallIn: Float = 9.0f,
        innerWallIn: Float = 4.5f
    ): List<RoomBlock> {
        val w = plotW.coerceIn(5f, 500f)
        val l = plotL.coerceIn(5f, 500f)
        val outerFt = round2(outerWallIn.coerceIn(2f, 24f) / 12f)
        val innerFt = round2(innerWallIn.coerceIn(2f, 18f) / 12f)
        val blocks = mutableListOf<RoomBlock>()

        // Extreme wide shallow strip (e.g. 50 x 7)
        if (w / l >= 2.2f) {
            var cx = 0f
            val stW = min(7f, snap(w * 0.14f))
            blocks.add(
                RoomBlock(
                    type = "stair", label = "Staircase", colorHex = 0xFFA855F7,
                    x = 0f, y = 0f, w = stW, h = l, wallThickness = outerFt,
                    door = BlockSide.BOTTOM, window = BlockSide.NONE
                )
            )
            cx += stW

            val kitW = snap(min(10f, (w - cx) * 0.22f))
            blocks.add(
                RoomBlock(
                    type = "kitchen", label = "Kitchen", colorHex = 0xFFF97316,
                    x = round2(cx), y = 0f, w = kitW, h = l, wallThickness = innerFt,
                    door = BlockSide.BOTTOM, window = BlockSide.TOP
                )
            )
            cx += kitW

            val bathW = snap(min(5f, (w - cx) * 0.14f))
            blocks.add(
                RoomBlock(
                    type = "bath", label = "Toilet", colorHex = 0xFF06B6D4,
                    x = round2(cx), y = 0f, w = bathW, h = l, wallThickness = innerFt,
                    door = BlockSide.BOTTOM, window = BlockSide.TOP
                )
            )
            cx += bathW

            val rem = w - cx
            val hallW = snap(rem * 0.38f)
            blocks.add(
                RoomBlock(
                    type = "living", label = "Living Hall", colorHex = 0xFF0EA5E9,
                    x = round2(cx), y = 0f, w = hallW, h = l, wallThickness = innerFt,
                    door = BlockSide.BOTTOM, window = BlockSide.BOTTOM
                )
            )
            cx += hallW

            val bedCount = max(1, opts.beds)
            val bw = snap((w - cx) / bedCount)
            for (i in 0 until bedCount) {
                val rw = if (i == bedCount - 1) round2(w - cx) else bw
                if (rw >= 2f) {
                    blocks.add(
                        RoomBlock(
                            type = if (i == 0) "master" else "bedroom",
                            label = if (i == 0) "Master Bed" else "Bedroom ${i + 1}",
                            colorHex = if (i == 0) 0xFF2563EB else 0xFF3B82F6,
                            x = round2(cx), y = 0f, w = rw, h = l, wallThickness = innerFt,
                            door = BlockSide.BOTTOM, window = BlockSide.BOTTOM
                        )
                    )
                    cx += rw
                }
            }
            return blocks
        }

        // Standard / Narrow / Villa layout
        val frontH = snap(min(l * 0.30f, 14f))
        val backH = snap(min(l * 0.32f, 13f))
        val midH = round2(l - frontH - backH)
        val stW = snap(min(max(w * 0.32f, 6f), 8f))

        // Staircase placement
        val sx: Float
        val sy: Float
        val sh: Float
        when (opts.stairPos) {
            StairPosition.FRONT_RIGHT -> {
                sx = w - stW; sy = l - frontH; sh = frontH
            }
            StairPosition.FRONT_LEFT -> {
                sx = 0f; sy = l - frontH; sh = frontH
            }
            StairPosition.MID_LEFT -> {
                sx = 0f; sy = backH; sh = min(max(midH, 4f), 11f)
            }
            StairPosition.MID_RIGHT -> {
                sx = w - stW; sy = backH; sh = min(max(midH, 4f), 11f)
            }
            StairPosition.BACK_LEFT -> {
                sx = 0f; sy = 0f; sh = backH
            }
            StairPosition.BACK_RIGHT -> {
                sx = w - stW; sy = 0f; sh = backH
            }
        }
        blocks.add(
            RoomBlock(
                type = "stair", label = "Staircase", colorHex = 0xFFA855F7,
                x = round2(sx), y = round2(sy), w = stW, h = round2(sh), wallThickness = outerFt,
                door = BlockSide.BOTTOM, window = BlockSide.NONE
            )
        )

        val isStairFront = opts.stairPos == StairPosition.FRONT_LEFT || opts.stairPos == StairPosition.FRONT_RIGHT
        val isStairMid = opts.stairPos == StairPosition.MID_LEFT || opts.stairPos == StairPosition.MID_RIGHT
        val isStairBack = opts.stairPos == StairPosition.BACK_LEFT || opts.stairPos == StairPosition.BACK_RIGHT

        // Front zone
        val frontRemW = round2(w - if (isStairFront) stW else 0f)
        val frontStartX = if (opts.stairPos == StairPosition.FRONT_LEFT) stW else 0f
        if (frontRemW >= 4f) {
            if (opts.shop) {
                val shW = if (opts.parking && frontRemW >= 12f) snap(frontRemW * 0.5f) else frontRemW
                blocks.add(
                    RoomBlock(
                        type = "shop", label = "Shop", colorHex = 0xFFEC4899,
                        x = round2(frontStartX), y = round2(l - frontH), w = shW, h = frontH,
                        wallThickness = outerFt, door = BlockSide.BOTTOM, window = BlockSide.BOTTOM
                    )
                )
                if (frontRemW - shW >= 4f) {
                    blocks.add(
                        RoomBlock(
                            type = "parking", label = "Parking", colorHex = 0xFF64748B,
                            x = round2(frontStartX + shW), y = round2(l - frontH),
                            w = round2(frontRemW - shW), h = frontH,
                            wallThickness = 0f, door = BlockSide.BOTTOM, window = BlockSide.NONE
                        )
                    )
                }
            } else if (opts.parking) {
                blocks.add(
                    RoomBlock(
                        type = "parking", label = "Parking / Porch", colorHex = 0xFF64748B,
                        x = round2(frontStartX), y = round2(l - frontH), w = frontRemW, h = frontH,
                        wallThickness = 0f, door = BlockSide.BOTTOM, window = BlockSide.NONE
                    )
                )
            } else {
                blocks.add(
                    RoomBlock(
                        type = "living", label = "Drawing Room", colorHex = 0xFF0EA5E9,
                        x = round2(frontStartX), y = round2(l - frontH), w = frontRemW, h = frontH,
                        wallThickness = outerFt, door = BlockSide.BOTTOM, window = BlockSide.BOTTOM
                    )
                )
            }
        }

        // Back zone: Bedrooms
        val backRemW = round2(w - if (isStairBack) stW else 0f)
        val backStartX = if (opts.stairPos == StairPosition.BACK_LEFT) stW else 0f
        val backBeds = if (backRemW >= 18f && opts.beds >= 2) 2 else 1
        val bw = snap(backRemW / backBeds)
        for (i in 0 until backBeds) {
            val rw = if (i == backBeds - 1) round2(backRemW - bw * i) else bw
            blocks.add(
                RoomBlock(
                    type = if (i == 0) "master" else "bedroom",
                    label = if (i == 0) "Master Bed" else "Bedroom 2",
                    colorHex = if (i == 0) 0xFF2563EB else 0xFF3B82F6,
                    x = round2(backStartX + bw * i), y = 0f, w = rw, h = backH,
                    wallThickness = innerFt, door = BlockSide.BOTTOM, window = BlockSide.TOP
                )
            )
        }

        // Middle zone: Kitchen, Bath, Living Hall (+ Puja / OTS)
        if (midH >= 4f) {
            val midStartX = if (opts.stairPos == StairPosition.MID_LEFT) stW else 0f
            val midW = round2(w - if (isStairMid) stW else 0f)
            val kitW = snap(min(midW * 0.36f, 9f))
            val bathH = snap(min(midH * 0.42f, 6f))
            val kitH = max(4f, round2(midH - bathH))
            val remBathH = max(3f, round2(midH - kitH))

            blocks.add(
                RoomBlock(
                    type = "kitchen", label = "Kitchen", colorHex = 0xFFF97316,
                    x = round2(midStartX), y = round2(backH), w = kitW, h = kitH,
                    wallThickness = innerFt, door = BlockSide.RIGHT, window = BlockSide.LEFT
                )
            )
            blocks.add(
                RoomBlock(
                    type = "bath", label = "Bath / WC", colorHex = 0xFF06B6D4,
                    x = round2(midStartX), y = round2(backH + kitH), w = kitW, h = remBathH,
                    wallThickness = innerFt, door = BlockSide.RIGHT, window = BlockSide.LEFT
                )
            )

            val hallX = round2(midStartX + kitW)
            val hallW = round2(midW - kitW)
            if (opts.puja && hallW >= 10f) {
                val pW = snap(min(4.5f, hallW * 0.32f))
                val pH = snap(min(5f, midH * 0.4f))
                blocks.add(
                    RoomBlock(
                        type = "puja", label = "Puja", colorHex = 0xFFF59E0B,
                        x = round2(hallX + hallW - pW), y = round2(backH), w = pW, h = pH,
                        wallThickness = innerFt, door = BlockSide.LEFT, window = BlockSide.NONE
                    )
                )
                blocks.add(
                    RoomBlock(
                        type = "living", label = "Living / Dining", colorHex = 0xFF0EA5E9,
                        x = hallX, y = round2(backH), w = round2(hallW - pW), h = midH,
                        wallThickness = innerFt, door = BlockSide.BOTTOM, window = BlockSide.RIGHT
                    )
                )
            } else if (hallW >= 4f) {
                blocks.add(
                    RoomBlock(
                        type = "living", label = "Living / Dining", colorHex = 0xFF0EA5E9,
                        x = hallX, y = round2(backH), w = hallW, h = midH,
                        wallThickness = innerFt, door = BlockSide.BOTTOM, window = BlockSide.RIGHT
                    )
                )
            }

            if (opts.ots && midW >= 14f) {
                blocks.add(
                    RoomBlock(
                        type = "ots", label = "OTS", colorHex = 0xFF94A3B8,
                        x = round2(w - 4f), y = round2(backH + midH - 4f), w = 4f, h = 4f,
                        wallThickness = innerFt, door = BlockSide.NONE, window = BlockSide.NONE
                    )
                )
            }
        }

        // Main Gate
        val gateW = min(8f, max(4f, frontRemW))
        blocks.add(
            RoomBlock(
                type = "gate", label = "Main Gate", colorHex = 0xFFFBBF24,
                x = round2(frontStartX + max(0f, frontRemW - gateW) / 2f),
                y = round2(l - 0.8f), w = gateW, h = 0.8f,
                wallThickness = 0f, door = BlockSide.NONE, window = BlockSide.NONE
            )
        )

        return blocks
    }

    fun copyForUpperFloor(groundBlocks: List<RoomBlock>): List<RoomBlock> =
        groundBlocks
            .filter { it.type != "gate" }
            .map { it.copy(id = "b_" + java.util.UUID.randomUUID().toString().take(8)) }

    fun parsePlotDimensions(text: String): Pair<Float, Float>? {
        val regex = Regex("(\\d+(?:\\.\\d+)?)\\s*[x×*]\\s*(\\d+(?:\\.\\d+)?)", RegexOption.IGNORE_CASE)
        val match = regex.find(text) ?: return null
        val w = match.groupValues[1].toFloatOrNull() ?: return null
        val l = match.groupValues[2].toFloatOrNull() ?: return null
        return Pair(w.coerceIn(5f, 500f), l.coerceIn(5f, 500f))
    }

    fun parseRequirementsOptions(
        text: String,
        selectedStair: StairPosition,
        selectedBeds: Int
    ): GenerationOptions {
        val lower = text.lowercase()
        val inferredStair = when {
            "front left" in lower -> StairPosition.FRONT_LEFT
            "front right" in lower -> StairPosition.FRONT_RIGHT
            "mid left" in lower || "middle left" in lower -> StairPosition.MID_LEFT
            "mid right" in lower || "middle right" in lower -> StairPosition.MID_RIGHT
            "back left" in lower -> StairPosition.BACK_LEFT
            "back right" in lower -> StairPosition.BACK_RIGHT
            else -> selectedStair
        }
        return GenerationOptions(
            stairPos = inferredStair,
            beds = selectedBeds.coerceIn(1, 4),
            shop = "shop" in lower || "dukan" in lower || "commercial" in lower,
            parking = "no parking" !in lower,
            puja = "puja" in lower || "pooja" in lower || "mandir" in lower,
            ots = "ots" in lower || "duct" in lower || "shaft" in lower
        )
    }
}
