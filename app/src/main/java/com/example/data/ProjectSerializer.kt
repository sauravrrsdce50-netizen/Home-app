package com.example.data

import com.example.model.BlockSide
import com.example.model.HouseProject
import com.example.model.Palette3D
import com.example.model.RoomBlock
import com.example.model.StudioOfficeInfo
import org.json.JSONArray
import org.json.JSONObject

object ProjectSerializer {

    fun toJson(project: HouseProject): String {
        val root = JSONObject()
        root.put("lang", project.lang)
        root.put("unit", project.unit)
        root.put("plotW", project.plotW.toDouble())
        root.put("plotL", project.plotL.toDouble())
        root.put("facing", project.facing)
        root.put("floors", project.floors)
        root.put("activeFloor", project.activeFloor)
        root.put("blueprint", project.blueprint)
        root.put("showVastu", project.showVastu)
        root.put("snap", project.snap.toDouble())
        root.put("dusk3d", project.dusk3d)
        root.put("palette3d", project.palette3d.key)
        root.put("elevDusk", project.elevDusk)
        root.put("elevPalette", project.elevPalette.key)
        root.put("ratePerSqft", project.ratePerSqft)
        root.put("outerWallInches", project.outerWallInches.toDouble())
        root.put("innerWallInches", project.innerWallInches.toDouble())
        root.put("uniformInnerWalls", project.uniformInnerWalls)
        root.put("showFurniture", project.showFurniture)
        root.put("showDoorsWindows", project.showDoorsWindows)
        root.put("showColumns", project.showColumns)
        root.put("columnWidthIn", project.columnWidthIn.toDouble())
        root.put("columnDepthIn", project.columnDepthIn.toDouble())
        root.put("officeAddress", project.officeAddress)
        root.put("officeMobile", project.officeMobile)

        val colsArr = JSONArray()
        for (c in project.customColumns) {
            val co = JSONObject()
            co.put("id", c.id)
            co.put("label", c.label)
            co.put("x", c.x.toDouble())
            co.put("y", c.y.toDouble())
            co.put("wIn", c.widthIn.toDouble())
            co.put("dIn", c.depthIn.toDouble())
            co.put("custom", c.isCustom)
            colsArr.put(co)
        }
        root.put("customColumns", colsArr)

        val floorsArray = JSONArray()
        for (i in 0 until 4) {
            val floorArr = JSONArray()
            val blocks = project.floorBlocks.getOrElse(i) { emptyList() }
            for (b in blocks) {
                val obj = JSONObject()
                obj.put("id", b.id)
                obj.put("type", b.type)
                obj.put("label", b.label)
                obj.put("color", String.format("#%06X", (0xFFFFFF and b.colorHex.toInt())))
                obj.put("x", b.x.toDouble())
                obj.put("y", b.y.toDouble())
                obj.put("w", b.w.toDouble())
                obj.put("h", b.h.toDouble())
                obj.put("wall", b.wallThickness.toDouble())
                obj.put("door", b.door.key)
                obj.put("win", b.window.key)
                obj.put("locked", b.locked)
                obj.put("doorW", b.doorWidthFt.toDouble())
                obj.put("winW", b.windowWidthFt.toDouble())
                obj.put("doorOff", b.doorOffsetRatio.toDouble())
                obj.put("doorH", b.doorHeightFt.toDouble())
                obj.put("doorType", b.doorType)
                obj.put("doorIn", b.doorSwingIn)
                obj.put("doorMir", b.doorMirrored)
                obj.put("stairType", b.stairType)
                floorArr.put(obj)
            }
            floorsArray.put(floorArr)
        }
        root.put("floorBlocks", floorsArray)
        return root.toString(2)
    }

    fun fromJson(json: String): HouseProject? {
        return try {
            val root = JSONObject(json)
            val plotW = root.optDouble("plotW", 20.0).toFloat().coerceIn(5f, 500f)
            val plotL = root.optDouble("plotL", 40.0).toFloat().coerceIn(5f, 500f)
            val floors = root.optInt("floors", 2).coerceIn(1, 4)
            val activeFloor = root.optInt("activeFloor", 0).coerceIn(0, floors - 1)

            val parsedCols = mutableListOf<com.example.model.CustomColumn>()
            val cArr = root.optJSONArray("customColumns")
            if (cArr != null) {
                for (i in 0 until cArr.length()) {
                    val co = cArr.optJSONObject(i) ?: continue
                    parsedCols.add(
                        com.example.model.CustomColumn(
                            id = co.optString("id", "col_${i + 1}"),
                            label = co.optString("label", "C${i + 1}"),
                            x = co.optDouble("x", 0.0).toFloat().coerceIn(0f, plotW),
                            y = co.optDouble("y", 0.0).toFloat().coerceIn(0f, plotL),
                            widthIn = co.optDouble("wIn", 9.0).toFloat().coerceIn(6f, 36f),
                            depthIn = co.optDouble("dIn", 12.0).toFloat().coerceIn(6f, 36f),
                            isCustom = co.optBoolean("custom", true)
                        )
                    )
                }
            }

            val parsedFloors = mutableListOf<List<RoomBlock>>()
            val floorsArr = root.optJSONArray("floorBlocks")
            for (i in 0 until 4) {
                val blockList = mutableListOf<RoomBlock>()
                val arr = floorsArr?.optJSONArray(i)
                if (arr != null) {
                    for (j in 0 until arr.length()) {
                        val obj = arr.optJSONObject(j) ?: continue
                        blockList.add(
                            RoomBlock(
                                id = obj.optString("id", "b_${i}_$j"),
                                type = obj.optString("type", "bedroom"),
                                label = obj.optString("label", "Room"),
                                colorHex = parseHexColor(obj.optString("color", "#3B82F6")),
                                x = obj.optDouble("x", 0.0).toFloat().coerceAtLeast(0f),
                                y = obj.optDouble("y", 0.0).toFloat().coerceAtLeast(0f),
                                w = obj.optDouble("w", 8.0).toFloat().coerceAtLeast(0.5f),
                                h = obj.optDouble("h", 8.0).toFloat().coerceAtLeast(0.5f),
                                wallThickness = obj.optDouble("wall", 0.38).toFloat().coerceIn(0f, 2.0f),
                                door = BlockSide.fromKey(obj.optString("door", "none")),
                                window = BlockSide.fromKey(obj.optString("win", "none")),
                                locked = obj.optBoolean("locked", false),
                                doorWidthFt = obj.optDouble("doorW", 3.0).toFloat().coerceIn(1.5f, 8.0f),
                                windowWidthFt = obj.optDouble("winW", 4.0).toFloat().coerceIn(1.5f, 10.0f),
                                doorOffsetRatio = obj.optDouble("doorOff", 0.5).toFloat().coerceIn(0.12f, 0.88f),
                                doorHeightFt = obj.optDouble("doorH", 7.0).toFloat().coerceIn(6.0f, 8.5f),
                                doorType = obj.optString("doorType", "single").ifBlank { "single" },
                                doorSwingIn = obj.optBoolean("doorIn", true),
                                doorMirrored = obj.optBoolean("doorMir", false),
                                stairType = obj.optString("stairType", "straight").ifBlank { "straight" }
                            )
                        )
                    }
                }
                parsedFloors.add(blockList)
            }

            HouseProject(
                lang = root.optString("lang", "en"),
                unit = root.optString("unit", "ft"),
                plotW = plotW,
                plotL = plotL,
                facing = root.optString("facing", "East"),
                floors = floors,
                activeFloor = activeFloor,
                blueprint = root.optBoolean("blueprint", true),
                showVastu = root.optBoolean("showVastu", false),
                snap = root.optDouble("snap", 0.5).toFloat(),
                dusk3d = root.optBoolean("dusk3d", true),
                palette3d = Palette3D.fromKey(root.optString("palette3d", "lightblue")),
                elevDusk = root.optBoolean("elevDusk", true),
                elevPalette = Palette3D.fromKey(root.optString("elevPalette", "lightblue")),
                ratePerSqft = root.optInt("ratePerSqft", 1650).coerceIn(1100, 3200),
                floorBlocks = parsedFloors,
                outerWallInches = root.optDouble("outerWallInches", 9.0).toFloat().coerceIn(2f, 24f),
                innerWallInches = root.optDouble("innerWallInches", 4.5).toFloat().coerceIn(2f, 18f),
                uniformInnerWalls = root.optBoolean("uniformInnerWalls", true),
                showFurniture = root.optBoolean("showFurniture", true),
                showDoorsWindows = root.optBoolean("showDoorsWindows", true),
                showColumns = root.optBoolean("showColumns", true),
                columnWidthIn = root.optDouble("columnWidthIn", 9.0).toFloat().coerceIn(6f, 36f),
                columnDepthIn = root.optDouble("columnDepthIn", 12.0).toFloat().coerceIn(6f, 36f),
                customColumns = parsedCols,
                officeAddress = root.optString("officeAddress", StudioOfficeInfo.FULL_ADDRESS).ifBlank { StudioOfficeInfo.FULL_ADDRESS },
                officeMobile = root.optString("officeMobile", StudioOfficeInfo.MOBILE).ifBlank { StudioOfficeInfo.MOBILE }
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseHexColor(hex: String): Long {
        return try {
            val clean = hex.trim().removePrefix("#")
            val rgb = clean.toLong(16)
            if (clean.length == 6) (0xFF000000L or rgb) else rgb
        } catch (_: Exception) {
            0xFF3B82F6L
        }
    }
}
