package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ProjectRepository
import com.example.data.ProjectSerializer
import com.example.data.ai.AiChatMessage
import com.example.data.ai.AuroGeminiService
import com.example.data.db.AuroDatabase
import com.example.model.AppTab
import com.example.model.BlockSide
import com.example.model.BlockTypeSpec
import com.example.model.GenerationOptions
import com.example.model.HouseProject
import com.example.model.Palette3D
import com.example.model.PlanGenerator
import com.example.model.PlotPreset
import com.example.model.RoomBlock
import com.example.model.StairPosition
import com.example.model.StructuralInputs
import com.example.model.snapValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

private const val TAG = "AuroViewModel"

sealed interface AiPlanUiState {
    data object Idle : AiPlanUiState
    data object Loading : AiPlanUiState
    data class Success(val summary: String) : AiPlanUiState
    data class Error(val message: String) : AiPlanUiState
}

sealed interface AiTextUiState {
    data object Idle : AiTextUiState
    data object Loading : AiTextUiState
    data class Streaming(val text: String) : AiTextUiState
    data class Success(val text: String) : AiTextUiState
    data class Error(val message: String) : AiTextUiState
}

data class AuroUiState(
    val isLoading: Boolean = true,
    val activeTab: AppTab = AppTab.STUDIO,
    val project: HouseProject = HouseProject(),
    val selectedBlockId: String? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val cutawayFloor: Float = 2f,
    val fitTrigger: Int = 0,
    val aiPlanState: AiPlanUiState = AiPlanUiState.Idle,
    val aiAuditState: AiTextUiState = AiTextUiState.Idle,
    val chatMessages: List<AiChatMessage> = emptyList(),
    val chatState: AiTextUiState = AiTextUiState.Idle,
    val structuralInputs: StructuralInputs = StructuralInputs()
) {
    val selectedBlock: RoomBlock?
        get() = selectedBlockId?.let { id -> project.currentBlocks.firstOrNull { it.id == id } }
}

class AuroViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ProjectRepository(AuroDatabase.getInstance(application).projectDao())
    private val geminiService = AuroGeminiService()

    private val _uiState = MutableStateFlow(AuroUiState())
    val uiState: StateFlow<AuroUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val undoStack = ArrayDeque<List<List<RoomBlock>>>()
    private val redoStack = ArrayDeque<List<List<RoomBlock>>>()
    private var saveJob: Job? = null

    init {
        viewModelScope.launch {
            val loaded = repository.loadOrCreateDefault()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    project = loaded,
                    cutawayFloor = loaded.floors.toFloat(),
                    fitTrigger = it.fitTrigger + 1
                )
            }
        }
    }

    private fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    private fun scheduleSave(project: HouseProject) {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(250)
            repository.saveProject(project)
        }
    }

    private fun pushHistory(currentBlocks: List<List<RoomBlock>>) {
        undoStack.addLast(currentBlocks.map { floor -> floor.map { it.copy() } })
        if (undoStack.size > 40) undoStack.removeFirst()
        redoStack.clear()
    }

    private fun updateProject(
        recordUndo: Boolean = false,
        transform: (HouseProject) -> HouseProject
    ) {
        _uiState.update { state ->
            if (recordUndo) {
                pushHistory(state.project.floorBlocks)
            }
            val updated = transform(state.project)
            scheduleSave(updated)
            state.copy(
                project = updated,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleLanguage() {
        updateProject { p ->
            val next = if (p.lang == "en") "hi" else "en"
            emitMessage(if (next == "hi") "भाषा: हिंदी" else "Language: English")
            p.copy(lang = next)
        }
    }

    fun selectBlock(id: String?) {
        _uiState.update { it.copy(selectedBlockId = id) }
    }

    fun triggerFitView() {
        _uiState.update { it.copy(fitTrigger = it.fitTrigger + 1) }
    }

    fun toggleBlueprint() {
        updateProject { it.copy(blueprint = !it.blueprint) }
    }

    fun toggleVastuGrid() {
        updateProject { it.copy(showVastu = !it.showVastu) }
    }

    fun setSnap(snap: Float) {
        updateProject { it.copy(snap = snap) }
    }

    fun toggleUnit() {
        updateProject { p ->
            val next = if (p.unit == "ft") "m" else "ft"
            emitMessage("Unit changed to $next")
            p.copy(unit = next)
        }
    }

    fun setPlotSize(width: Float, length: Float) {
        val w = width.coerceIn(5f, 500f)
        val l = length.coerceIn(5f, 500f)
        updateProject { it.copy(plotW = w, plotL = l) }
        triggerFitView()
    }

    fun swapPlotDimensions() {
        updateProject { p -> p.copy(plotW = p.plotL, plotL = p.plotW) }
        triggerFitView()
        emitMessage("Swapped plot width & length")
    }

    fun setFacing(facing: String) {
        updateProject { it.copy(facing = facing) }
    }

    fun setFloors(floors: Int) {
        val safeFloors = floors.coerceIn(1, 4)
        updateProject { p ->
            p.copy(
                floors = safeFloors,
                activeFloor = p.activeFloor.coerceIn(0, safeFloors - 1)
            )
        }
        _uiState.update { it.copy(cutawayFloor = safeFloors.toFloat()) }
    }

    fun setActiveFloor(floor: Int) {
        _uiState.update { state ->
            val safe = floor.coerceIn(0, state.project.floors - 1)
            val updated = state.project.copy(activeFloor = safe)
            scheduleSave(updated)
            state.copy(project = updated, selectedBlockId = null)
        }
    }

    fun copyGroundToCurrentFloor() {
        val state = _uiState.value
        if (state.project.activeFloor == 0) {
            emitMessage("Switch to 1st, 2nd or 3rd floor first")
            return
        }
        updateProject(recordUndo = true) { p ->
            val copied = PlanGenerator.copyForUpperFloor(p.floorBlocks.firstOrNull().orEmpty())
            val mutableFloors = p.floorBlocks.toMutableList()
            while (mutableFloors.size < 4) mutableFloors.add(emptyList())
            mutableFloors[p.activeFloor] = copied
            p.copy(floorBlocks = mutableFloors)
        }
        _uiState.update { it.copy(selectedBlockId = null) }
        emitMessage("Copied Ground Floor layout")
    }

    fun clearCurrentFloor() {
        updateProject(recordUndo = true) { p ->
            val mutableFloors = p.floorBlocks.toMutableList()
            while (mutableFloors.size < 4) mutableFloors.add(emptyList())
            mutableFloors[p.activeFloor] = emptyList()
            p.copy(floorBlocks = mutableFloors)
        }
        _uiState.update { it.copy(selectedBlockId = null) }
        emitMessage("Cleared current floor")
    }

    fun addBlock(spec: BlockTypeSpec) {
        val p = _uiState.value.project
        val bw = min(spec.defaultW, p.plotW)
        val bh = min(spec.defaultH, p.plotL)
        val newBlock = RoomBlock(
            type = spec.type,
            label = spec.label,
            colorHex = spec.colorHex,
            x = snapValue(max(0f, (p.plotW - bw) / 2f), p.snap),
            y = snapValue(max(0f, (p.plotL - bh) / 2f), p.snap),
            w = bw,
            h = bh,
            wallThickness = if (spec.type == "parking" || spec.type == "gate" || spec.type == "passage") 0f else 0.38f,
            door = if (spec.type == "gate" || spec.type == "column" || spec.type == "ots" || spec.type == "passage") BlockSide.NONE else BlockSide.BOTTOM,
            window = BlockSide.NONE
        )
        updateProject(recordUndo = true) { proj ->
            val mutableFloors = proj.floorBlocks.toMutableList()
            while (mutableFloors.size < 4) mutableFloors.add(emptyList())
            mutableFloors[proj.activeFloor] = mutableFloors[proj.activeFloor] + newBlock
            proj.copy(floorBlocks = mutableFloors)
        }
        _uiState.update { it.copy(selectedBlockId = newBlock.id) }
        emitMessage("Added ${spec.label}")
    }

    fun beginGestureEdit() {
        pushHistory(_uiState.value.project.floorBlocks)
        _uiState.update {
            it.copy(canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty())
        }
    }

    fun updateBlockById(id: String, recordUndo: Boolean = false, transform: (RoomBlock, HouseProject) -> RoomBlock) {
        updateProject(recordUndo = recordUndo) { p ->
            val mutableFloors = p.floorBlocks.toMutableList()
            while (mutableFloors.size < 4) mutableFloors.add(emptyList())
            val floor = mutableFloors[p.activeFloor].map { b ->
                if (b.id == id) {
                    val nb = transform(b, p)
                    val safeW = nb.w.coerceIn(0.5f, p.plotW)
                    val safeH = nb.h.coerceIn(0.5f, p.plotL)
                    val safeX = nb.x.coerceIn(0f, max(0f, p.plotW - safeW))
                    val safeY = nb.y.coerceIn(0f, max(0f, p.plotL - safeH))
                    nb.copy(x = safeX, y = safeY, w = safeW, h = safeH)
                } else b
            }
            mutableFloors[p.activeFloor] = floor
            p.copy(floorBlocks = mutableFloors)
        }
    }

    fun swapSelectedBlockDimensions() {
        val id = _uiState.value.selectedBlockId ?: return
        updateBlockById(id, recordUndo = true) { b, p ->
            val newW = min(p.plotW - b.x, b.h)
            val newH = min(p.plotL - b.y, b.w)
            b.copy(w = max(0.5f, newW), h = max(0.5f, newH))
        }
        emitMessage("Swapped block W ↔ L")
    }

    fun duplicateSelectedBlock() {
        val block = _uiState.value.selectedBlock ?: return
        val copy = block.copy(
            id = "b_" + UUID.randomUUID().toString().take(8),
            x = min(_uiState.value.project.plotW - block.w, block.x + 1f),
            y = min(_uiState.value.project.plotL - block.h, block.y + 1f),
            locked = false
        )
        updateProject(recordUndo = true) { p ->
            val mutableFloors = p.floorBlocks.toMutableList()
            mutableFloors[p.activeFloor] = mutableFloors[p.activeFloor] + copy
            p.copy(floorBlocks = mutableFloors)
        }
        _uiState.update { it.copy(selectedBlockId = copy.id) }
        emitMessage("Block duplicated")
    }

    fun splitSelectedBlockVertical() {
        val block = _uiState.value.selectedBlock ?: return
        if (block.w < 2f) {
            emitMessage("Block is too narrow to split")
            return
        }
        val hw = kotlin.math.round((block.w / 2f) * 100f) / 100f
        val rw = kotlin.math.round((block.w - hw) * 100f) / 100f
        val right = block.copy(
            id = "b_" + UUID.randomUUID().toString().take(8),
            x = kotlin.math.round((block.x + hw) * 100f) / 100f,
            w = rw,
            label = "${block.label} 2"
        )
        updateProject(recordUndo = true) { p ->
            val mutableFloors = p.floorBlocks.toMutableList()
            val updatedFloor = mutableFloors[p.activeFloor].flatMap { b ->
                if (b.id == block.id) listOf(b.copy(w = hw), right) else listOf(b)
            }
            mutableFloors[p.activeFloor] = updatedFloor
            p.copy(floorBlocks = mutableFloors)
        }
        emitMessage("Split Left / Right")
    }

    fun splitSelectedBlockHorizontal() {
        val block = _uiState.value.selectedBlock ?: return
        if (block.h < 2f) {
            emitMessage("Block is too short to split")
            return
        }
        val hh = kotlin.math.round((block.h / 2f) * 100f) / 100f
        val bh = kotlin.math.round((block.h - hh) * 100f) / 100f
        val bottom = block.copy(
            id = "b_" + UUID.randomUUID().toString().take(8),
            y = kotlin.math.round((block.y + hh) * 100f) / 100f,
            h = bh,
            label = "${block.label} 2"
        )
        updateProject(recordUndo = true) { p ->
            val mutableFloors = p.floorBlocks.toMutableList()
            val updatedFloor = mutableFloors[p.activeFloor].flatMap { b ->
                if (b.id == block.id) listOf(b.copy(h = hh), bottom) else listOf(b)
            }
            mutableFloors[p.activeFloor] = updatedFloor
            p.copy(floorBlocks = mutableFloors)
        }
        emitMessage("Split Top / Bottom")
    }

    fun toggleLockSelectedBlock() {
        val block = _uiState.value.selectedBlock ?: return
        updateBlockById(block.id, recordUndo = false) { b, _ -> b.copy(locked = !b.locked) }
        emitMessage(if (block.locked) "Block unlocked" else "Block locked")
    }

    fun deleteSelectedBlock() {
        val id = _uiState.value.selectedBlockId ?: return
        updateProject(recordUndo = true) { p ->
            val mutableFloors = p.floorBlocks.toMutableList()
            mutableFloors[p.activeFloor] = mutableFloors[p.activeFloor].filterNot { it.id == id }
            p.copy(floorBlocks = mutableFloors)
        }
        _uiState.update { it.copy(selectedBlockId = null) }
        emitMessage("Block deleted")
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_uiState.value.project.floorBlocks.map { floor -> floor.map { it.copy() } })
        _uiState.update { state ->
            val updated = state.project.copy(floorBlocks = previous)
            scheduleSave(updated)
            state.copy(
                project = updated,
                selectedBlockId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_uiState.value.project.floorBlocks.map { floor -> floor.map { it.copy() } })
        _uiState.update { state ->
            val updated = state.project.copy(floorBlocks = next)
            scheduleSave(updated)
            state.copy(
                project = updated,
                selectedBlockId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun applyPreset(preset: PlotPreset) {
        updateProject(recordUndo = true) { p ->
            val ground = PlanGenerator.generateDefaultPlan(
                preset.width, preset.length, GenerationOptions(beds = preset.beds)
            )
            val first = PlanGenerator.copyForUpperFloor(ground)
            p.copy(
                plotW = preset.width,
                plotL = preset.length,
                activeFloor = 0,
                floorBlocks = listOf(ground, first, emptyList(), emptyList())
            )
        }
        _uiState.update {
            it.copy(
                selectedBlockId = null,
                activeTab = AppTab.STUDIO,
                fitTrigger = it.fitTrigger + 1
            )
        }
        emitMessage("Loaded ${preset.title} (${preset.subtitle})")
    }

    fun startBlankCanvas() {
        updateProject(recordUndo = true) { p ->
            val mutableFloors = p.floorBlocks.toMutableList()
            while (mutableFloors.size < 4) mutableFloors.add(emptyList())
            mutableFloors[p.activeFloor] = emptyList()
            p.copy(floorBlocks = mutableFloors)
        }
        _uiState.update {
            it.copy(
                selectedBlockId = null,
                activeTab = AppTab.STUDIO,
                fitTrigger = it.fitTrigger + 1
            )
        }
        emitMessage("Blank canvas ready")
    }

    fun generateFromRequirements(
        requirementText: String,
        stairPosition: StairPosition,
        beds: Int
    ) {
        val current = _uiState.value.project
        val dims = PlanGenerator.parsePlotDimensions(requirementText)
        val w = dims?.first ?: current.plotW
        val l = dims?.second ?: current.plotL
        val opts = PlanGenerator.parseRequirementsOptions(requirementText, stairPosition, beds)

        updateProject(recordUndo = true) { p ->
            val ground = PlanGenerator.generateDefaultPlan(w, l, opts)
            val first = PlanGenerator.copyForUpperFloor(ground)
            p.copy(
                plotW = w,
                plotL = l,
                activeFloor = 0,
                floorBlocks = listOf(ground, first, emptyList(), emptyList())
            )
        }
        _uiState.update {
            it.copy(
                selectedBlockId = null,
                activeTab = AppTab.STUDIO,
                fitTrigger = it.fitTrigger + 1
            )
        }
        emitMessage("Generated custom editable blocks!")
    }

    fun toggleLighting3D() {
        updateProject { it.copy(dusk3d = !it.dusk3d) }
    }

    fun setPalette3D(palette: Palette3D) {
        updateProject { it.copy(palette3d = palette) }
    }

    fun setCutawayFloor(value: Float) {
        _uiState.update { it.copy(cutawayFloor = value.coerceIn(1f, it.project.floors.toFloat())) }
    }

    fun toggleElevationLighting() {
        updateProject { it.copy(elevDusk = !it.elevDusk) }
    }

    fun setElevationPalette(palette: Palette3D) {
        updateProject { it.copy(elevPalette = palette) }
    }

    fun setCostRate(rate: Int) {
        updateProject { it.copy(ratePerSqft = rate.coerceIn(1100, 3200)) }
    }

    fun updateStructuralInputs(transform: (StructuralInputs) -> StructuralInputs) {
        _uiState.update { it.copy(structuralInputs = transform(it.structuralInputs)) }
    }

    fun resetStructuralInputs() {
        _uiState.update { it.copy(structuralInputs = StructuralInputs()) }
        emitMessage("Reset structural inputs to IS 456 defaults")
    }

    fun exportProjectJson(): String = ProjectSerializer.toJson(_uiState.value.project)

    fun importProjectJson(json: String): Boolean {
        val parsed = ProjectSerializer.fromJson(json)
        if (parsed == null) {
            emitMessage("Invalid Aura design JSON file")
            return false
        }
        pushHistory(_uiState.value.project.floorBlocks)
        scheduleSave(parsed)
        _uiState.update {
            it.copy(
                project = parsed,
                selectedBlockId = null,
                cutawayFloor = parsed.floors.toFloat(),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                fitTrigger = it.fitTrigger + 1
            )
        }
        emitMessage("Project loaded successfully!")
        return true
    }

    fun generatePlanWithGemini(
        requirementText: String,
        stairPosition: StairPosition,
        beds: Int
    ) {
        if (_uiState.value.aiPlanState is AiPlanUiState.Loading) return
        val snapshot = _uiState.value.project
        _uiState.update { it.copy(aiPlanState = AiPlanUiState.Loading) }

        viewModelScope.launch {
            try {
                val aiPlan = geminiService.generateFloorPlan(
                    currentProject = snapshot,
                    requirementsText = requirementText,
                    stairPosition = stairPosition,
                    bedrooms = beds
                )
                val upperFloor = PlanGenerator.copyForUpperFloor(aiPlan.blocks)
                updateProject(recordUndo = true) { p ->
                    p.copy(
                        plotW = aiPlan.plotW,
                        plotL = aiPlan.plotL,
                        facing = aiPlan.facing,
                        floors = aiPlan.floors,
                        activeFloor = 0,
                        floorBlocks = listOf(aiPlan.blocks, upperFloor, emptyList(), emptyList())
                    )
                }
                _uiState.update {
                    it.copy(
                        selectedBlockId = null,
                        cutawayFloor = aiPlan.floors.toFloat(),
                        aiPlanState = AiPlanUiState.Success(aiPlan.summary),
                        activeTab = AppTab.STUDIO,
                        fitTrigger = it.fitTrigger + 1
                    )
                }
                emitMessage("Gemini AI created ${aiPlan.blocks.size} editable blocks!")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini floor plan generation timed out", e)
                _uiState.update {
                    it.copy(aiPlanState = AiPlanUiState.Error("Gemini AI timed out. Please try again."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini floor plan generation failed", e)
                _uiState.update {
                    it.copy(
                        aiPlanState = AiPlanUiState.Error(
                            formatAiError(e, "Failed to generate floor plan with Gemini AI.")
                        )
                    )
                }
            }
        }
    }

    fun dismissAiPlanState() {
        _uiState.update { it.copy(aiPlanState = AiPlanUiState.Idle) }
    }

    fun sendArchitectChatMessage(message: String) {
        val trimmed = message.trim()
        if (trimmed.isEmpty()) return
        if (_uiState.value.chatState is AiTextUiState.Loading ||
            _uiState.value.chatState is AiTextUiState.Streaming
        ) return

        val priorHistory = _uiState.value.chatMessages
        val projectSnapshot = _uiState.value.project
        _uiState.update {
            it.copy(
                chatMessages = it.chatMessages + AiChatMessage(isUser = true, text = trimmed),
                chatState = AiTextUiState.Loading
            )
        }

        viewModelScope.launch {
            try {
                val reply = geminiService.streamArchitectChat(
                    project = projectSnapshot,
                    history = priorHistory,
                    userMessage = trimmed,
                    onChunk = { accumulated ->
                        _uiState.update { it.copy(chatState = AiTextUiState.Streaming(accumulated)) }
                    }
                )
                if (reply.isNotBlank()) {
                    _uiState.update {
                        it.copy(
                            chatMessages = it.chatMessages + AiChatMessage(isUser = false, text = reply),
                            chatState = AiTextUiState.Success(reply)
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(chatState = AiTextUiState.Error("Gemini returned an empty response."))
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini architect chat timed out", e)
                _uiState.update {
                    it.copy(chatState = AiTextUiState.Error("Request timed out. Please try again."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini architect chat failed", e)
                _uiState.update {
                    it.copy(
                        chatState = AiTextUiState.Error(
                            formatAiError(e, "Gemini chat failed. Check connection and try again.")
                        )
                    )
                }
            }
        }
    }

    fun clearArchitectChat() {
        _uiState.update { it.copy(chatMessages = emptyList(), chatState = AiTextUiState.Idle) }
    }

    fun runAiVastuAudit() {
        if (_uiState.value.aiAuditState is AiTextUiState.Loading ||
            _uiState.value.aiAuditState is AiTextUiState.Streaming
        ) return

        val projectSnapshot = _uiState.value.project
        _uiState.update { it.copy(aiAuditState = AiTextUiState.Loading) }

        viewModelScope.launch {
            try {
                val result = geminiService.streamVastuAudit(
                    project = projectSnapshot,
                    onChunk = { accumulated ->
                        _uiState.update { it.copy(aiAuditState = AiTextUiState.Streaming(accumulated)) }
                    }
                )
                if (result.isNotBlank()) {
                    _uiState.update { it.copy(aiAuditState = AiTextUiState.Success(result)) }
                } else {
                    _uiState.update {
                        it.copy(aiAuditState = AiTextUiState.Error("Gemini returned an empty Vastu report."))
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini Vastu audit timed out", e)
                _uiState.update {
                    it.copy(aiAuditState = AiTextUiState.Error("Audit timed out. Please try again."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini Vastu audit failed", e)
                _uiState.update {
                    it.copy(
                        aiAuditState = AiTextUiState.Error(
                            formatAiError(e, "Failed to run AI Vastu audit.")
                        )
                    )
                }
            }
        }
    }

    private fun formatAiError(e: Exception, fallback: String): String {
        val raw = (e.message ?: e.localizedMessage).orEmpty()
        val lower = raw.lowercase()
        return when {
            "default firebaseapp is not initialized" in lower || "firebaseapp.initializeapp" in lower ->
                "Firebase is not configured in this APK (app/google-services.json was missing when built). Add app/google-services.json to your GitHub repo or GOOGLE_SERVICES_JSON secret and rebuild the APK."
            "403" in lower || "app check" in lower || "appcheck" in lower || "attestation" in lower ->
                "Gemini blocked by Firebase App Check (HTTP 403). If running a sideloaded Debug APK outside the preview emulator, register the device's App Check debug token in Firebase Console or install a release build."
            "unable to resolve host" in lower || "failed to connect" in lower || "network" in lower ->
                "No internet connection. Please connect to Wi-Fi or mobile data and try again."
            "429" in lower || "quota" in lower || "resource exhausted" in lower || "rate limit" in lower ->
                "Gemini rate limit reached. Please wait a moment and try again."
            "400" in lower ->
                "Gemini could not process the request format (HTTP 400). Try shortening or rephrasing your prompt."
            raw.isNotBlank() -> raw
            else -> fallback
        }
    }

    fun notifyMessage(message: String) {
        emitMessage(message)
    }
}
