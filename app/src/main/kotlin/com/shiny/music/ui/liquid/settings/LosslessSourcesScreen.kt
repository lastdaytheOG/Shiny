package com.shiny.music.ui.liquid.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.ArrowCircleDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigation.NavController
import androidx.compose.ui.res.stringResource
import com.shiny.music.R
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.playback.lossless.AddonManifest
import com.shiny.music.playback.lossless.AddonSettingSpec
import com.shiny.music.playback.lossless.BitPerfectUsbKey
import com.shiny.music.playback.lossless.DirectoryAlbum
import com.shiny.music.playback.lossless.ExtensionPreview
import com.shiny.music.playback.lossless.JsModuleEntry
import com.shiny.music.playback.lossless.LosslessQualityCeiling
import com.shiny.music.playback.lossless.LosslessQualityCeilingKey
import com.shiny.music.playback.lossless.LosslessSelectionMode
import com.shiny.music.playback.lossless.LosslessSelectionModeKey
import com.shiny.music.playback.lossless.ProviderSettings
import com.shiny.music.playback.lossless.ProviderStore
import com.shiny.music.playback.lossless.SourceHealthSnapshot
import com.shiny.music.playback.lossless.SourceHealthState
import com.shiny.music.playback.lossless.SourceProbeResult
import com.shiny.music.playback.lossless.SourceProxyMode
import com.shiny.music.playback.lossless.SourceType
import com.shiny.music.playback.lossless.appProxyActive
import com.shiny.music.playback.lossless.defaultAddonSettingValues
import com.shiny.music.playback.lossless.directoryAlbum
import com.shiny.music.playback.lossless.downloadAndSaveJsModule
import com.shiny.music.playback.lossless.fetchAddonManifest
import com.shiny.music.playback.lossless.inspectExtensionUrl
import com.shiny.music.playback.lossless.jsModuleFile
import com.shiny.music.playback.lossless.moveUnified
import com.shiny.music.playback.lossless.normalizeAddonManifestUrl
import com.shiny.music.playback.lossless.normalizeExtensionUrl
import com.shiny.music.playback.lossless.orderedForLossless
import com.shiny.music.playback.lossless.parseProxyEndpoint
import com.shiny.music.playback.lossless.probeJsModule
import com.shiny.music.playback.lossless.probeLosslessSource
import com.shiny.music.playback.lossless.setPriorityPinned
import java.io.File
import com.shiny.music.ui.liquid.Hairline
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.utils.rememberEnumPreference
import com.shiny.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LosslessSourcesScreen(navController: NavController) {
    val context = LocalContext.current.applicationContext
    val service = LocalPlayerConnection.current?.service
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = Liquid.colors
    val revision by ProviderStore.revision.collectAsState()
    val healthMap by (service?.losslessHealth?.collectAsState() ?: remember { mutableStateOf(emptyMap()) })

    var selectionMode by rememberEnumPreference(LosslessSelectionModeKey, LosslessSelectionMode.StrictPriority)
    var qualityCeiling by rememberEnumPreference(LosslessQualityCeilingKey, LosslessQualityCeiling.Auto)
    var bitPerfectUsb by rememberPreference(BitPerfectUsbKey, false)

    var sources by remember { mutableStateOf<List<ProviderSettings>?>(null) }
    var dragPreview by remember { mutableStateOf<List<ProviderSettings>?>(null) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowHeights = remember { mutableStateMapOf<String, Float>() }

    var loadError by remember { mutableStateOf<String?>(null) }
    var cacheResetNote by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var showAddAddon by remember { mutableStateOf(false) }
    var showDirectory by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ProviderSettings?>(null) }
    var qualityPickerTarget by remember { mutableStateOf<ProviderSettings?>(null) }
    var proxyPickerTarget by remember { mutableStateOf<ProviderSettings?>(null) }
    var pendingDelete by remember { mutableStateOf<ProviderSettings?>(null) }

    val usbStatus by produceState(service?.usbBitPerfectStatus().orEmpty(), bitPerfectUsb, service) {
        while (true) {
            value = service?.usbBitPerfectStatus()
                ?: context.getString(if (android.os.Build.VERSION.SDK_INT < 34) R.string.usb_needs_android_14 else R.string.usb_no_dac)
            delay(1_500)
        }
    }

    LaunchedEffect(revision) {
        runCatching { withContext(Dispatchers.IO) { ProviderStore.read(context) } }
            .onSuccess {
                sources = it
                loadError = null
            }
            .onFailure { loadError = context.getString(R.string.lossless_couldnt_unlock_saved_sources) }
    }

    fun persist(updated: List<ProviderSettings>, onDone: (() -> Unit)? = null) {
        if (saving) return
        saving = true
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { ProviderStore.save(context, updated) } }
                .onSuccess {
                    sources = updated
                    loadError = null
                    onDone?.invoke()
                }
                .onFailure { loadError = context.getString(R.string.lossless_couldnt_save_sources_check_the_details) }
            saving = false
        }
    }

    val ordered = remember(sources, dragPreview) {
        dragPreview ?: sources.orEmpty().orderedForLossless()
    }

    fun startDrag(id: String) {
        if (saving || ordered.size < 2) return
        draggingId = id
        dragOffsetY = 0f
        dragPreview = ordered
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun updateDrag(deltaY: Float) {
        val activeId = draggingId ?: return
        val list = dragPreview?.toMutableList() ?: return
        var index = list.indexOfFirst { it.id == activeId }
        if (index < 0) return
        dragOffsetY += deltaY
        var changed = false
        while (index < list.lastIndex) {
            val swap = list[index + 1]
            val swapHeight = rowHeights[swap.id] ?: rowHeights[activeId] ?: 140f
            if (dragOffsetY > swapHeight * 0.55f) {
                list[index + 1] = list[index]
                list[index] = swap
                dragOffsetY -= swapHeight
                index++
                changed = true
            } else break
        }
        while (index > 0) {
            val swap = list[index - 1]
            val swapHeight = rowHeights[swap.id] ?: rowHeights[activeId] ?: 140f
            if (dragOffsetY < -swapHeight * 0.55f) {
                list[index - 1] = list[index]
                list[index] = swap
                dragOffsetY += swapHeight
                index--
                changed = true
            } else break
        }
        val minOffset = if (index == 0) 0f else -(rowHeights[list[index - 1].id] ?: 140f) * 0.9f
        val maxOffset = if (index == list.lastIndex) 0f else (rowHeights[list[index + 1].id] ?: 140f) * 0.9f
        dragOffsetY = dragOffsetY.coerceIn(minOffset, maxOffset)
        if (changed) {
            dragPreview = list
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun finishDrag() {
        val finalOrder = dragPreview
        val movedId = draggingId
        draggingId = null
        dragOffsetY = 0f
        dragPreview = null
        if (finalOrder != null) {
            val normalized = finalOrder.mapIndexed { idx, item ->
                val prevPinned = idx > 0 && finalOrder[idx - 1].priorityPinned
                val nextPinned = idx < finalOrder.lastIndex && finalOrder[idx + 1].priorityPinned
                val pinned = when {
                    item.id == movedId && nextPinned -> true
                    item.id == movedId && item.priorityPinned && !prevPinned && idx > 0 -> false
                    else -> item.priorityPinned
                }
                item.copy(sortOrder = idx, priority = (idx + 1).coerceAtMost(9), priorityPinned = pinned)
            }
            if (normalized != sources.orEmpty().orderedForLossless()) {
                persist(normalized)
            }
        }
    }

    SettingsPage(title = stringResource(R.string.lossless_sources), navController = navController) {
        if (loadError != null) {
            item(key = "error") {
                SettingsSection {
                    SettingsNote(loadError.orEmpty())
                }
            }
        }

        item(key = "priority_sources") {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.lossless_sources_tried_in_this_order),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.7.sp,
                    color = colors.secondaryLabel,
                    modifier = Modifier.padding(start = SettingsCardMargin + 6.dp, end = SettingsGutter, top = 16.dp, bottom = 8.dp),
                )
                val rim = settingsCardRim()
                val cardShape = RoundedCornerShape(22.dp)
                Column(
                    Modifier
                        .padding(horizontal = SettingsCardMargin)
                        .fillMaxWidth()
                        .then(if (draggingId == null) Modifier.clip(cardShape) else Modifier)
                        .background(settingsCard(), cardShape)
                        .then(if (rim != null) Modifier.border(0.5.dp, rim, cardShape) else Modifier),
                ) {
                    if (sources == null && loadError == null) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                                color = colors.accent,
                            )
                        }
                    } else {
                        ordered.forEachIndexed { index, source ->
                            key(source.id) {
                                LosslessSourceRow(
                                    rank = index + 1,
                                    source = source,
                                    health = healthMap[source.id],
                                    dragging = draggingId == source.id,
                                    dragOffsetY = if (draggingId == source.id) dragOffsetY else 0f,
                                    reorderable = ordered.size > 1,
                                    enabledActions = !saving,
                                    divider = index != ordered.lastIndex,
                                    onMeasuredHeight = { h -> rowHeights[source.id] = h },
                                    onToggleEnabled = { enabled ->
                                        persist(sources.orEmpty().map { if (it.id == source.id) it.copy(enabled = enabled) else it })
                                    },
                                    onOpenQuality = { qualityPickerTarget = source },
                                    onOpenProxy = { proxyPickerTarget = source },
                                    onClick = { editing = source },
                                    onGrabStart = { startDrag(source.id) },
                                    onGrabDelta = { dy -> updateDrag(dy) },
                                    onGrabEnd = { finishDrag() },
                                )
                            }
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.lossless_drag_to_reorder_immediately_tap_quality),
                    style = LiquidTypography.footnote,
                    color = colors.secondaryLabel,
                    modifier = Modifier.padding(start = SettingsCardMargin + 6.dp, end = SettingsGutter, top = 8.dp),
                )
            }
        }

        item(key = "add_source") {
            SettingsSection(
                title = stringResource(R.string.lossless_add_source),
            ) {
                SettingsRow(
                    title = stringResource(R.string.lossless_add_source),
                    subtitle = stringResource(R.string.lossless_manifest_or_module_url),
                    glyph = {
                        Icon(
                            imageVector = Icons.Rounded.AddLink,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    chevron = true,
                    onClick = { showAddAddon = true },
                )
                SettingsRow(
                    title = SourceType.Subsonic.label,
                    subtitle = stringResource(R.string.lossless_self_hosted_library_with_token_auth),
                    glyph = {
                        Icon(
                            imageVector = Icons.Rounded.Dns,
                            contentDescription = null,
                            tint = colors.secondaryLabel,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    chevron = true,
                    onClick = { editing = ProviderSettings(SourceType.Subsonic, name = "") },
                )
                SettingsRow(
                    title = SourceType.Jellyfin.label,
                    subtitle = stringResource(R.string.lossless_direct_static_audio_streaming),
                    glyph = {
                        Icon(
                            imageVector = Icons.Rounded.CloudQueue,
                            contentDescription = null,
                            tint = colors.secondaryLabel,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    chevron = true,
                    onClick = { editing = ProviderSettings(SourceType.Jellyfin, name = "") },
                )
                SettingsRow(
                    title = SourceType.Api.label,
                    subtitle = stringResource(R.string.lossless_custom_json_search_endpoint_returning_flac),
                    glyph = {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = colors.secondaryLabel,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    chevron = true,
                    divider = false,
                    onClick = { editing = ProviderSettings(SourceType.Api, name = "") },
                )
            }
        }

        item(key = "policy") {
            SettingsSection(
                title = stringResource(R.string.lossless_selection_output),
                footer = stringResource(R.string.lossless_auto_limits_quality_on_mobile_data),
            ) {
                SettingsSegmentedRow(
                    title = stringResource(R.string.lossless_selection_mode),
                    options = LosslessSelectionMode.entries,
                    selected = selectionMode,
                    label = { context.getString(it.label) },
                    onSelect = { selectionMode = it },
                )
                SettingsSegmentedRow(
                    title = stringResource(R.string.lossless_quality_ceiling),
                    options = LosslessQualityCeiling.entries,
                    selected = qualityCeiling,
                    label = { context.getString(it.label) },
                    onSelect = { qualityCeiling = it },
                )
                SettingsToggleRow(
                    title = stringResource(R.string.lossless_bit_perfect_usb_output),
                    subtitle = usbStatus,
                    checked = bitPerfectUsb,
                    enabled = android.os.Build.VERSION.SDK_INT >= 34,
                    onCheckedChange = { bitPerfectUsb = it },
                )
                SettingsRow(
                    title = stringResource(R.string.lossless_reset_cooldown_miss_cache),
                    subtitle = cacheResetNote ?: stringResource(R.string.lossless_clear_temporary_provider_pauses_and_24),
                    glyph = {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = colors.secondaryLabel,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    divider = false,
                    enabled = service != null,
                    onClick = {
                        service?.resetLosslessHealth(null)
                        cacheResetNote = context.getString(R.string.lossless_cooldowns_and_miss_cache_cleared)
                    },
                )
            }
        }

        item(key = "tail") { SettingsTailSpace() }
    }

    val qualityTarget = qualityPickerTarget
    if (qualityTarget != null) {
        ModalBottomSheet(
            onDismissRequest = { qualityPickerTarget = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = settingsCard(),
            contentColor = colors.label,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        ) {
            QualityPickerSheetContent(
                source = qualityTarget,
                saving = saving,
                onApplyAddonSetting = { key, value ->
                    val updated = sources.orEmpty().map {
                        if (it.id == qualityTarget.id) it.copy(addonSettings = it.addonSettings + (key to value)) else it
                    }
                    persist(updated) { qualityPickerTarget = null }
                },
                onApplyCeiling = { ceilingCode ->
                    val updated = sources.orEmpty().map {
                        if (it.id == qualityTarget.id) it.copy(qualityOverride = ceilingCode) else it
                    }
                    persist(updated) { qualityPickerTarget = null }
                },
            )
        }
    }

    val proxyTarget = proxyPickerTarget
    if (proxyTarget != null) {
        ModalBottomSheet(
            onDismissRequest = { proxyPickerTarget = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = settingsCard(),
            contentColor = colors.label,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        ) {
            ProxyPickerSheetContent(
                source = proxyTarget,
                saving = saving,
                onSave = { mode, url, type, user, pass ->
                    val updated = sources.orEmpty().map {
                        if (it.id == proxyTarget.id) {
                            it.copy(
                                proxyMode = mode,
                                customProxyUrl = url.trim(),
                                customProxyType = type,
                                customProxyUser = user,
                                customProxyPass = pass,
                            )
                        } else it
                    }
                    persist(updated) { proxyPickerTarget = null }
                },
                onClose = { proxyPickerTarget = null },
            )
        }
    }

    if (showDirectory) {
        ModalBottomSheet(
            onDismissRequest = { showDirectory = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = settingsCard(),
            contentColor = colors.label,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        ) {
            DirectoryContent(ordered, saving, loadError) { entry ->
                if (sources != null && ordered.none { it.type == entry.type }) {
                    persist((ordered + entry).mapIndexed { index, source -> source.copy(sortOrder = index) })
                }
            }
        }
    }

    if (showAddAddon) {
        ModalBottomSheet(
            onDismissRequest = { if (!saving) showAddAddon = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = settingsCard(),
            contentColor = colors.label,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        ) {
            AddAddonSheetContent(
                saving = saving,
                onAdd = { manifestUrl, manifest, token, makePriority, allowLocalHttp ->
                    val list = sources.orEmpty()
                    val existing = list.firstOrNull {
                        it.type == SourceType.Addon &&
                            normalizeAddonManifestUrl(it.endpoint, allowLocalHttp)?.toString() == manifestUrl
                    }
                    val defaults = defaultAddonSettingValues(manifest.settings)
                    val mergedSettings = if (existing != null) {
                        val validKeys = manifest.settings.map { it.key }.toSet()
                        defaults + existing.addonSettings.filterKeys { it in validKeys }
                    } else defaults
                    val entry = ProviderSettings(
                        type = SourceType.Addon,
                        name = manifest.name,
                        endpoint = manifestUrl,
                        secret = token.trim(),
                        enabled = true,
                        priority = existing?.priority ?: 1,
                        seconds = existing?.seconds ?: 18,
                        id = existing?.id ?: UUID.randomUUID().toString(),
                        priorityPinned = makePriority || existing?.priorityPinned == true,
                        sortOrder = existing?.sortOrder ?: list.size,
                        allowInsecureLocal = allowLocalHttp,
                        proxyMode = existing?.proxyMode ?: SourceProxyMode.App,
                        customProxyUrl = existing?.customProxyUrl.orEmpty(),
                        customProxyType = existing?.customProxyType ?: "HTTP",
                        customProxyUser = existing?.customProxyUser.orEmpty(),
                        customProxyPass = existing?.customProxyPass.orEmpty(),
                        qualityOverride = existing?.qualityOverride,
                        addonVersion = manifest.version,
                        addonDescription = manifest.description,
                        addonAllowDownloads = manifest.allowDownloads,
                        addonCheckValidLossless = manifest.checkValidLossless,
                        addonFormats = manifest.formats,
                        addonCapabilities = manifest.capabilities,
                        addonSettingsSchema = manifest.settings,
                        addonSettings = mergedSettings,
                    )
                    val baseList = list.filterNot { it.id == entry.id } + entry
                    val updated = if (makePriority) baseList.setPriorityPinned(entry.id, true) else baseList
                    persist(updated) { showAddAddon = false }
                },
                onInstallJsModules = { entries ->
                    persist(entries) { showAddAddon = false }
                },
                existingSources = sources.orEmpty(),
                onClose = { if (!saving) showAddAddon = false },
            )
        }
    }

    val currentEdit = editing
    if (currentEdit != null) {
        val original = sources.orEmpty().firstOrNull { it.id == currentEdit.id }
        val editIndex = ordered.indexOfFirst { it.id == currentEdit.id }
        ModalBottomSheet(
            onDismissRequest = { if (!saving) editing = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = settingsCard(),
            contentColor = colors.label,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        ) {
            SourceEditorSheetContent(
                initial = currentEdit,
                isExisting = original != null,
                canMoveUp = editIndex > 0,
                canMoveDown = editIndex in 0 until ordered.lastIndex,
                health = healthMap[currentEdit.id],
                saving = saving,
                onMove = { delta ->
                    persist(sources.orEmpty().moveUnified(currentEdit.id, delta))
                },
                onSave = { updatedItem ->
                    val list = sources.orEmpty()
                    val latestOriginal = list.firstOrNull { it.id == currentEdit.id }
                    val preservedOrder = updatedItem.copy(
                        sortOrder = latestOriginal?.sortOrder ?: updatedItem.sortOrder,
                        priority = latestOriginal?.priority ?: updatedItem.priority,
                    )
                    val rotated = if (latestOriginal != null && (
                            latestOriginal.endpoint != preservedOrder.endpoint ||
                                latestOriginal.user != preservedOrder.user ||
                                latestOriginal.secret != preservedOrder.secret ||
                                (preservedOrder.type == SourceType.JsModule && latestOriginal.jsModuleUrl != preservedOrder.jsModuleUrl)
                            )
                    ) {
                        val nextId = UUID.randomUUID().toString()
                        if (preservedOrder.type == SourceType.JsModule) {
                            val dir = File(context.noBackupFilesDir, "js-modules")
                            val oldFile = jsModuleFile(dir, latestOriginal.id)
                            val newFile = jsModuleFile(dir, nextId)
                            if (oldFile.isFile) runCatching { oldFile.renameTo(newFile) }
                        }
                        preservedOrder.copy(id = nextId)
                    } else preservedOrder
                    val withOrder = if (latestOriginal == null && rotated.sortOrder == null && list.any { it.sortOrder != null }) {
                        rotated.copy(sortOrder = list.size)
                    } else rotated
                    val replaced = list.filterNot { it.id == currentEdit.id } + withOrder
                    val finalList = if (withOrder.priorityPinned && latestOriginal?.priorityPinned != true) {
                        replaced.setPriorityPinned(withOrder.id, true)
                    } else replaced
                    persist(finalList) { editing = null }
                },
                onResetHealth = {
                    service?.resetLosslessHealth(currentEdit.id)
                },
                onPersistRefreshedModule = { refreshed ->
                    val list = sources.orEmpty()
                    if (list.any { it.id == refreshed.id }) {
                        val nextList = list.map {
                            if (it.id == refreshed.id) it.copy(
                                jsModuleUrl = refreshed.jsModuleUrl,
                                jsModuleSha256 = refreshed.jsModuleSha256,
                            ) else it
                        }
                        persist(nextList)
                    }
                },
                onRequestDelete = {
                    if (original != null && !original.builtin) pendingDelete = original
                },
                onClose = { if (!saving) editing = null },
            )
        }
    }

    val toDelete = pendingDelete
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = settingsCard(),
            titleContentColor = colors.label,
            textContentColor = colors.secondaryLabel,
            title = { Text(stringResource(R.string.lossless_remove, toDelete.name)) },
            text = { Text(stringResource(R.string.lossless_this_source_and_its_saved_settings)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        editing = null
                        if (toDelete.type == SourceType.JsModule) {
                            runCatching { jsModuleFile(File(context.noBackupFilesDir, "js-modules"), toDelete.id).delete() }
                        }
                        persist(sources.orEmpty().filterNot { it.id == toDelete.id })
                    },
                    enabled = !saving,
                ) {
                    Text(stringResource(R.string.lossless_remove_2), color = colors.destructive)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.lossless_cancel), color = colors.label)
                }
            },
        )
    }
}

private fun ProviderSettings.qualitySettingSpec(): AddonSettingSpec? =
    addonSettingsSchema.firstOrNull {
        it.type == "select" && it.options.isNotEmpty() && it.key.contains("quality", ignoreCase = true)
    }

@Composable
private fun ProviderSettings.qualityLabel(): String {
    val spec = qualitySettingSpec()
    if (spec != null) {
        val value = addonSettings[spec.key] ?: spec.default
        return spec.options.firstOrNull { it.value == value }?.label ?: value.ifBlank { stringResource(R.string.lossless_auto) }
    }
    return when (qualityOverride?.uppercase()) {
        "HIRES" -> stringResource(R.string.lossless_hi_res)
        "CD" -> stringResource(R.string.lossless_cd_16_48)
        else -> stringResource(R.string.lossless_lossless)
    }
}

@Composable
private fun ProviderSettings.proxyLabel(): String = when (proxyMode) {
    SourceProxyMode.App -> if (appProxyActive()) stringResource(R.string.lossless_using_the_app_proxy) else stringResource(R.string.lossless_direct_no_app_proxy)
    SourceProxyMode.Direct -> stringResource(R.string.lossless_direct_connection)
    SourceProxyMode.Custom -> {
        val host = parseProxyEndpoint(customProxyUrl)?.second?.first
        if (!host.isNullOrBlank()) stringResource(R.string.lossless_proxy, host) else stringResource(R.string.lossless_custom_proxy)
    }
}

private val SourceHealthState.label: Int
    get() = when (this) {
        SourceHealthState.Idle -> R.string.lossless_state_idle
        SourceHealthState.Healthy -> R.string.lossless_state_healthy
        SourceHealthState.Cooldown -> R.string.lossless_state_cooldown
        SourceHealthState.Skipped -> R.string.lossless_state_skipped
    }

private fun SourceType.iconVector(): ImageVector = when (this) {
    SourceType.Addon, SourceType.JsModule, SourceType.OpenAlbums, SourceType.Netlabels -> Icons.Rounded.Extension
    SourceType.Subsonic -> Icons.Rounded.Dns
    SourceType.Jellyfin -> Icons.Rounded.CloudQueue
    SourceType.Api -> Icons.Rounded.Tune
    SourceType.Archive -> Icons.Rounded.Public
    SourceType.Commons -> Icons.Rounded.Public
}

@Composable
private fun LosslessSourceRow(
    rank: Int,
    source: ProviderSettings,
    health: SourceHealthSnapshot?,
    dragging: Boolean,
    dragOffsetY: Float,
    reorderable: Boolean,
    enabledActions: Boolean,
    divider: Boolean,
    onMeasuredHeight: (Float) -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onOpenQuality: () -> Unit,
    onOpenProxy: () -> Unit,
    onClick: () -> Unit,
    onGrabStart: () -> Unit,
    onGrabDelta: (Float) -> Unit,
    onGrabEnd: () -> Unit,
) {
    val colors = Liquid.colors
    val latestStart by rememberUpdatedState(onGrabStart)
    val latestDelta by rememberUpdatedState(onGrabDelta)
    val latestEnd by rememberUpdatedState(onGrabEnd)

    val detailLine = buildList {
        when (source.type) {
            SourceType.JsModule -> {
                add(if (source.addonVersion.isNotBlank()) stringResource(R.string.lossless_js_v, source.addonVersion) else stringResource(R.string.lossless_js_module))
                if (source.jsModuleAuthor.isNotBlank()) add(source.jsModuleAuthor)
                if (source.addonFormats.isNotEmpty()) addAll(source.addonFormats) else add("FLAC")
                addAll(source.addonCapabilities)
            }
            SourceType.Addon -> {
                add(if (source.addonVersion.isNotBlank()) "${source.name} v${source.addonVersion}" else source.name)
                if (source.addonFormats.isNotEmpty()) addAll(source.addonFormats) else add("FLAC")
                addAll(source.addonCapabilities)
            }
            SourceType.OpenAlbums, SourceType.Netlabels -> {
                add(stringResource(R.string.lossless_internet_archive))
                add("FLAC")
                add(stringResource(R.string.lossless_lossless))
            }
            SourceType.Archive, SourceType.Commons -> {
                add(stringResource(R.string.lossless_built_in))
                add("FLAC")
                add(stringResource(R.string.lossless_s, source.seconds))
            }
            SourceType.Api -> {
                add(stringResource(R.string.lossless_custom_api))
                add("FLAC")
                add(stringResource(R.string.lossless_s, source.seconds))
            }
            else -> {
                add(stringResource(R.string.lossless_server))
                add("FLAC")
                add(stringResource(R.string.lossless_s, source.seconds))
            }
        }
        if (source.allowInsecureLocal && source.endpoint.startsWith("http://", true)) add(stringResource(R.string.lossless_lan))
        when (health?.state) {
            SourceHealthState.Healthy -> health.lastLatencyMs?.let { add(stringResource(R.string.lossless_ms, it)) }
            SourceHealthState.Cooldown -> add(stringResource(R.string.lossless_cooldown_s, (health.resumeAtMs / 1000L).coerceAtLeast(1L)))
            SourceHealthState.Skipped -> add(stringResource(R.string.lossless_wired_usb_only))
            else -> Unit
        }
    }.distinct().joinToString(" · ")

    val downloadsAllowed = (source.type != SourceType.Addon && source.type != SourceType.JsModule) || source.addonAllowDownloads
    val healthDotColor = when {
        !source.enabled -> null
        health?.state == SourceHealthState.Cooldown -> colors.destructive
        health?.state == SourceHealthState.Healthy -> if (colors.isDark) Color(0xFF30D158) else Color(0xFF1F7A3E)
        else -> null
    }
    val dragShape = RoundedCornerShape(18.dp)

    Box(
        Modifier
            .fillMaxWidth()
            .zIndex(if (dragging) 10f else 0f)
            .onSizeChanged { onMeasuredHeight(it.height.toFloat()) }
            .graphicsLayer {
                if (dragOffsetY != 0f || dragging) {
                    translationY = dragOffsetY
                    scaleX = if (dragging) 1.02f else 1f
                    scaleY = if (dragging) 1.02f else 1f
                }
            }
            .then(
                if (dragging) {
                    Modifier
                        .shadow(14.dp, dragShape, clip = false)
                        .clip(dragShape)
                        .background(colors.tertiaryGroupedBackground, dragShape)
                        .border(0.75.dp, colors.accent.copy(alpha = 0.42f), dragShape)
                } else Modifier,
            )
            .then(
                if (reorderable) {
                    Modifier.pointerInput(source.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { latestStart() },
                            onDragEnd = { latestEnd() },
                            onDragCancel = { latestEnd() },
                            onDrag = { change, amount ->
                                change.consume()
                                latestDelta(amount.y)
                            },
                        )
                    }
                } else Modifier,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = rank.toString(),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (source.enabled) colors.secondaryLabel else colors.tertiaryLabel,
                    modifier = Modifier.width(18.dp),
                )
                Icon(
                    imageVector = source.type.iconVector(),
                    contentDescription = null,
                    tint = if (source.enabled) colors.label else colors.tertiaryLabel,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(12.dp))
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(enabled = enabledActions && !dragging, onClick = onClick),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = source.name,
                        fontSize = 16.5.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (source.enabled) colors.label else colors.tertiaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (source.priorityPinned && source.enabled) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = stringResource(R.string.lossless_priority),
                            tint = colors.accent,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    if (healthDotColor != null && source.enabled) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(healthDotColor),
                        )
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 36.dp, height = 38.dp)
                        .then(
                            if (reorderable) {
                                Modifier.pointerInput(source.id) {
                                    detectVerticalDragGestures(
                                        onDragStart = { latestStart() },
                                        onDragEnd = { latestEnd() },
                                        onDragCancel = { latestEnd() },
                                        onVerticalDrag = { change, amount ->
                                            change.consume()
                                            latestDelta(amount)
                                        },
                                    )
                                }
                            } else Modifier,
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = stringResource(R.string.lossless_reorder, source.name),
                        tint = colors.tertiaryLabel.copy(alpha = if (dragging) 0.95f else 0.7f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 52.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(enabled = enabledActions && !dragging, onClick = onClick),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(enabled = enabledActions && !dragging, onClick = onOpenQuality)
                            .padding(vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = if (source.enabled) colors.secondaryLabel else colors.tertiaryLabel,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = source.qualityLabel(),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (source.enabled) colors.secondaryLabel else colors.tertiaryLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = colors.tertiaryLabel,
                            modifier = Modifier.size(14.dp),
                        )
                    }

                    Text(
                        text = detailLine,
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                        color = if (health?.state == SourceHealthState.Cooldown && source.enabled) {
                            colors.destructive
                        } else colors.tertiaryLabel,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (downloadsAllowed) Icons.Rounded.ArrowCircleDown else Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = colors.tertiaryLabel,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (downloadsAllowed) stringResource(R.string.lossless_downloads_allowed) else stringResource(R.string.lossless_streaming_only),
                            fontSize = 12.5.sp,
                            color = colors.secondaryLabel,
                            maxLines = 1,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(enabled = enabledActions && !dragging, onClick = onOpenProxy)
                            .padding(vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = when (source.proxyMode) {
                                SourceProxyMode.Direct -> Icons.Rounded.Public
                                SourceProxyMode.Custom -> Icons.Rounded.VpnLock
                                SourceProxyMode.App -> Icons.Rounded.Router
                            },
                            contentDescription = null,
                            tint = colors.tertiaryLabel,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = source.proxyLabel(),
                            fontSize = 12.5.sp,
                            color = colors.secondaryLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = colors.tertiaryLabel,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                SettingsSwitch(
                    checked = source.enabled,
                    onCheckedChange = if (enabledActions && !dragging) onToggleEnabled else null,
                    enabled = enabledActions,
                )
            }
        }
        if (divider && !dragging) {
            Hairline(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(end = 18.dp),
                startIndent = 66.dp,
                color = colors.panelSeparator,
            )
        }
    }
}

@Composable
private fun QualityPickerSheetContent(
    source: ProviderSettings,
    saving: Boolean,
    onApplyAddonSetting: (key: String, value: String) -> Unit,
    onApplyCeiling: (String?) -> Unit,
) {
    val colors = Liquid.colors
    val spec = source.qualitySettingSpec()
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.lossless_quality, source.name),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = colors.label,
        )
        Text(
            text = if (spec != null) {
                stringResource(R.string.lossless_sent_directly_to_this_addon_when)
            } else {
                stringResource(R.string.lossless_overrides_the_global_quality_ceiling_for)
            },
            style = LiquidTypography.footnote,
            color = colors.secondaryLabel,
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.quaternaryFill),
        ) {
            if (spec != null) {
                val activeVal = source.addonSettings[spec.key] ?: spec.default
                spec.options.forEachIndexed { idx, opt ->
                    val selected = opt.value == activeVal
                    SettingsRow(
                        title = opt.label,
                        divider = idx != spec.options.lastIndex,
                        enabled = !saving,
                        trailing = {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = if (selected) colors.accent else Color.Transparent,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = { onApplyAddonSetting(spec.key, opt.value) },
                    )
                }
            } else {
                val options = listOf(
                    Triple(null, stringResource(R.string.lossless_follow_global_ceiling), stringResource(R.string.lossless_use_auto_hi_res_or_cd)),
                    Triple("HIRES", stringResource(R.string.lossless_hi_res), stringResource(R.string.lossless_allow_24_bit_and_high_sample)),
                    Triple("CD", stringResource(R.string.lossless_cd_16_bit_48_khz), stringResource(R.string.lossless_cap_streams_from_this_source_at)),
                )
                options.forEachIndexed { idx, (code, label, desc) ->
                    val selected = source.qualityOverride?.uppercase() == code
                    SettingsRow(
                        title = label,
                        subtitle = desc,
                        divider = idx != options.lastIndex,
                        enabled = !saving,
                        trailing = {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = if (selected) colors.accent else Color.Transparent,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = { onApplyCeiling(code) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProxyPickerSheetContent(
    source: ProviderSettings,
    saving: Boolean,
    onSave: (SourceProxyMode, String, String, String, String) -> Unit,
    onClose: () -> Unit,
) {
    val colors = Liquid.colors
    var mode by remember(source) { mutableStateOf(source.proxyMode) }
    var url by remember(source) { mutableStateOf(source.customProxyUrl) }
    var type by remember(source) { mutableStateOf(source.customProxyType) }
    var user by remember(source) { mutableStateOf(source.customProxyUser) }
    var pass by remember(source) { mutableStateOf(source.customProxyPass) }

    val customValid = mode != SourceProxyMode.Custom || parseProxyEndpoint(url) != null
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.panelSeparator,
        focusedTextColor = colors.label,
        unfocusedTextColor = colors.label,
        focusedLabelColor = colors.accent,
        unfocusedLabelColor = colors.secondaryLabel,
        cursorColor = colors.accent,
    )

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.lossless_proxy_2, source.name),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = colors.label,
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.quaternaryFill),
        ) {
            val modes = listOf(
                Triple(SourceProxyMode.App, stringResource(R.string.lossless_app_proxy), if (appProxyActive()) stringResource(R.string.lossless_follow_shinys_global_proxy) else stringResource(R.string.lossless_direct_while_app_proxy_is_off)),
                Triple(SourceProxyMode.Direct, stringResource(R.string.lossless_direct_connection), stringResource(R.string.lossless_bypass_shinys_app_proxy_for_this)),
                Triple(SourceProxyMode.Custom, stringResource(R.string.lossless_custom_proxy), stringResource(R.string.lossless_use_a_dedicated_http_or_socks)),
            )
            modes.forEachIndexed { idx, (opt, title, sub) ->
                SettingsRow(
                    title = title,
                    subtitle = sub,
                    divider = idx != modes.lastIndex,
                    trailing = {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = if (mode == opt) colors.accent else Color.Transparent,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    onClick = { mode = opt },
                )
            }
        }
        if (mode == SourceProxyMode.Custom) {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                singleLine = true,
                label = { Text(stringResource(R.string.lossless_proxy_host_port)) },
                placeholder = { Text("127.0.0.1:7890 or socks5://host:1080") },
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.quaternaryFill),
            ) {
                SettingsSegmentedRow(
                    title = stringResource(R.string.lossless_protocol),
                    options = listOf("HTTP", "SOCKS"),
                    selected = type,
                    label = { it },
                    onSelect = { type = it },
                    divider = false,
                )
            }
            OutlinedTextField(
                value = user,
                onValueChange = { user = it },
                singleLine = true,
                label = { Text(stringResource(R.string.lossless_username_optional)) },
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = pass,
                onValueChange = { pass = it },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                label = { Text(stringResource(R.string.lossless_password_optional)) },
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onClose,
                enabled = !saving,
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text(stringResource(R.string.lossless_cancel), color = colors.label)
            }
            Button(
                onClick = { onSave(mode, url, type, user, pass) },
                enabled = !saving && customValid,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text(stringResource(R.string.lossless_save))
            }
        }
    }
}

@Composable
private fun ProbeResultCard(result: SourceProbeResult) {
    val colors = Liquid.colors
    val statusColor = when {
        result.ok -> if (colors.isDark) Color(0xFF30D158) else Color(0xFF1F7A3E)
        result.unverified -> colors.secondaryLabel
        else -> colors.destructive
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.quaternaryFill)
            .border(0.5.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (result.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = result.summary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = statusColor,
            )
        }
        result.steps.forEach { step ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Text(
                    text = step.label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.secondaryLabel,
                    modifier = Modifier.width(82.dp),
                )
                Text(
                    text = step.detail,
                    fontSize = 12.sp,
                    color = if (step.ok) colors.label else colors.destructive,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun AddAddonSheetContent(
    saving: Boolean,
    existingSources: List<ProviderSettings>,
    onAdd: (manifestUrl: String, manifest: AddonManifest, token: String, makePriority: Boolean, allowLocalHttp: Boolean) -> Unit,
    onInstallJsModules: (List<ProviderSettings>) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val colors = Liquid.colors
    val scope = rememberCoroutineScope()
    var urlInput by remember { mutableStateOf("") }
    var tokenInput by remember { mutableStateOf("") }
    var makePriority by remember { mutableStateOf(true) }
    var allowLocalHttp by remember { mutableStateOf(false) }
    var fetching by remember { mutableStateOf(false) }
    var installing by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<ExtensionPreview?>(null) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var probe by remember { mutableStateOf<SourceProbeResult?>(null) }

    fun fetchManifest() {
        if (fetching || saving || installing) return
        val normalized = normalizeExtensionUrl(urlInput, allowLocalHttp)
        if (normalized == null) {
            error = if (allowLocalHttp) {
                context.getString(R.string.lossless_enter_a_valid_https_url_or)
            } else {
                context.getString(R.string.lossless_enter_a_valid_https_manifest_json)
            }
            preview = null
            probe = null
            return
        }
        fetching = true
        error = null
        probe = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { inspectExtensionUrl(normalized.toString(), tokenInput, allowLocalHttp) }
            }.onSuccess { result ->
                preview = result
                urlInput = when (result) {
                    is ExtensionPreview.HttpAddon -> result.manifestUrl
                    is ExtensionPreview.JsPack -> result.manifestUrl
                }
                if (result is ExtensionPreview.JsPack) {
                    selectedIds = setOfNotNull(result.modules.firstOrNull()?.id)
                }
                error = null
            }.onFailure {
                preview = null
                error = it.message?.removePrefix("Catalogue ")?.take(140) ?: context.getString(R.string.lossless_couldnt_fetch_addon_or_module)
            }
            fetching = false
        }
    }

    fun testLoaded() {
        val current = preview as? ExtensionPreview.HttpAddon ?: return
        if (testing || saving) return
        testing = true
        scope.launch {
            val testConfig = ProviderSettings(
                type = SourceType.Addon,
                name = current.manifest.name,
                endpoint = current.manifestUrl,
                secret = tokenInput.trim(),
                allowInsecureLocal = allowLocalHttp,
                addonAllowDownloads = current.manifest.allowDownloads,
                addonCheckValidLossless = current.manifest.checkValidLossless,
                addonFormats = current.manifest.formats,
                addonCapabilities = current.manifest.capabilities,
                addonSettingsSchema = current.manifest.settings,
                addonSettings = defaultAddonSettingValues(current.manifest.settings),
            )
            probe = withContext(Dispatchers.IO) { probeLosslessSource(testConfig) }
            testing = false
        }
    }

    fun installSelectedPack(pack: ExtensionPreview.JsPack) {
        val chosen = pack.modules.filter { it.id in selectedIds }
        if (chosen.isEmpty() || installing || saving) return
        installing = true
        error = null
        scope.launch {
            val modulesDir = File(context.noBackupFilesDir, "js-modules")
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    var updated = existingSources
                    val addedIds = mutableListOf<String>()
                    for (entry in chosen) {
                        val existing = updated.firstOrNull {
                            it.type == SourceType.JsModule && it.jsModuleUrl == entry.downloadUrl
                        }
                        val sourceId = existing?.id ?: "js-${UUID.randomUUID()}"
                        val sha = downloadAndSaveJsModule(
                            entry = entry,
                            sourceId = sourceId,
                            modulesDir = modulesDir,
                            bearerToken = tokenInput.trim(),
                            allowInsecureLocal = allowLocalHttp,
                            proxy = existing?.proxySpec(),
                        )
                        val saved = ProviderSettings(
                            type = SourceType.JsModule,
                            name = entry.name,
                            endpoint = pack.manifestUrl,
                            secret = tokenInput.trim(),
                            enabled = true,
                            priority = existing?.priority ?: 1,
                            seconds = existing?.seconds ?: 18,
                            id = sourceId,
                            priorityPinned = existing?.priorityPinned == true,
                            sortOrder = existing?.sortOrder ?: updated.size,
                            allowInsecureLocal = allowLocalHttp,
                            proxyMode = existing?.proxyMode ?: SourceProxyMode.App,
                            customProxyUrl = existing?.customProxyUrl.orEmpty(),
                            customProxyType = existing?.customProxyType ?: "HTTP",
                            customProxyUser = existing?.customProxyUser.orEmpty(),
                            customProxyPass = existing?.customProxyPass.orEmpty(),
                            qualityOverride = existing?.qualityOverride,
                            addonVersion = entry.version,
                            addonDescription = entry.description,
                            addonAllowDownloads = entry.allowDownloads,
                            addonCheckValidLossless = entry.checkValidLossless,
                            addonFormats = entry.formats,
                            addonCapabilities = entry.capabilities,
                            addonSettingsSchema = existing?.addonSettingsSchema.orEmpty(),
                            addonSettings = existing?.addonSettings.orEmpty(),
                            jsModuleUrl = entry.downloadUrl,
                            jsModuleAuthor = entry.author,
                            jsModuleSha256 = sha,
                        )
                        updated = updated.filterNot { it.id == sourceId } + saved
                        addedIds += sourceId
                    }
                    if (makePriority && addedIds.isNotEmpty()) {
                        updated = updated.setPriorityPinned(addedIds.first(), true)
                    }
                    updated
                }
            }
            result.onSuccess { updated ->
                onInstallJsModules(updated)
            }.onFailure {
                error = it.message?.take(140) ?: context.getString(R.string.lossless_couldnt_download_module_script)
            }
            installing = false
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.panelSeparator,
        focusedTextColor = colors.label,
        unfocusedTextColor = colors.label,
        focusedLabelColor = colors.accent,
        unfocusedLabelColor = colors.secondaryLabel,
        cursorColor = colors.accent,
    )

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.lossless_add_addon_or_module), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.label)
        Text(
            text = stringResource(R.string.lossless_supports_manifest_sources_and_javascript_modules),
            style = LiquidTypography.footnote,
            color = colors.secondaryLabel,
        )
        OutlinedTextField(
            value = urlInput,
            onValueChange = {
                urlInput = it.replace(Regex("[\\r\\n]+"), "").trim()
                preview = null
                probe = null
                error = null
            },
            label = { Text(stringResource(R.string.lossless_manifest_or_js_url)) },
            placeholder = { Text("https://example.com/manifest.json") },
            singleLine = true,
            maxLines = 1,
            colors = fieldColors,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { fetchManifest() }),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = tokenInput,
            onValueChange = {
                tokenInput = it
                preview = null
                probe = null
            },
            label = { Text(stringResource(R.string.lossless_bearer_token_optional)) },
            singleLine = true,
            maxLines = 1,
            visualTransformation = PasswordVisualTransformation(),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth(),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.quaternaryFill),
        ) {
            SettingsToggleRow(
                title = stringResource(R.string.lossless_make_priority_for_lossless),
                subtitle = stringResource(R.string.lossless_try_this_addon_module_first_ahead),
                checked = makePriority,
                onCheckedChange = { makePriority = it },
            )
            SettingsToggleRow(
                title = stringResource(R.string.lossless_allow_local_http_lan),
                subtitle = stringResource(R.string.lossless_loopback_192_168_x_x_10),
                checked = allowLocalHttp,
                onCheckedChange = {
                    allowLocalHttp = it
                    preview = null
                    probe = null
                    error = null
                },
                divider = false,
            )
        }

        if (error != null) {
            Text(error.orEmpty(), style = LiquidTypography.footnote, color = colors.destructive)
        }

        when (val loaded = preview) {
            is ExtensionPreview.HttpAddon -> {
                val manifest = loaded.manifest
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.quaternaryFill)
                        .border(0.5.dp, colors.panelSeparator, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = manifest.name,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.label,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (manifest.version.isNotBlank()) {
                            Text(
                                text = "v${manifest.version}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.accent,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.accent.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (manifest.description.isNotBlank()) {
                        Text(
                            text = manifest.description,
                            fontSize = 12.5.sp,
                            color = colors.secondaryLabel,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = buildList {
                            add(manifest.resources.joinToString(" · "))
                            if (manifest.formats.isNotEmpty()) add(manifest.formats.joinToString("/"))
                            addAll(manifest.capabilities)
                            add(if (manifest.allowDownloads) stringResource(R.string.lossless_downloads_allowed) else stringResource(R.string.lossless_streaming_only))
                            if (manifest.checkValidLossless) add(stringResource(R.string.lossless_wired_usb_output_check))
                        }.distinct().joinToString(" · "),
                        fontSize = 12.sp,
                        color = colors.tertiaryLabel,
                    )
                    OutlinedButton(
                        onClick = ::testLoaded,
                        enabled = !testing && !saving,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (testing) stringResource(R.string.lossless_testing_search_stream_206) else stringResource(R.string.lossless_test_addon), color = colors.label)
                    }
                }
            }
            is ExtensionPreview.JsPack -> {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.quaternaryFill)
                        .border(0.5.dp, colors.panelSeparator, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = loaded.name,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.label,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (loaded.version.isNotBlank()) {
                            Text(
                                text = "v${loaded.version}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.accent,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.accent.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.lossless_runs_in_an_isolated_quickjs_sandbox),
                        fontSize = 12.sp,
                        color = colors.secondaryLabel,
                    )
                    if (loaded.modules.size > 1) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.lossless_of_selected, selectedIds.size, loaded.modules.size), fontSize = 12.sp, color = colors.tertiaryLabel)
                            Text(
                                text = if (selectedIds.size == loaded.modules.size) stringResource(R.string.lossless_clear) else stringResource(R.string.lossless_select_all),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accent,
                                modifier = Modifier.clickable {
                                    selectedIds = if (selectedIds.size == loaded.modules.size) emptySet()
                                    else loaded.modules.map { it.id }.toSet()
                                },
                            )
                        }
                    }
                    loaded.modules.forEachIndexed { idx, mod ->
                        val checked = mod.id in selectedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedIds = if (checked) selectedIds - mod.id else selectedIds + mod.id
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.Extension,
                                contentDescription = null,
                                tint = if (checked) colors.accent else colors.tertiaryLabel,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(mod.name, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val meta = buildList {
                                    if (mod.author.isNotBlank()) add(mod.author)
                                    if (mod.version.isNotBlank()) add("v${mod.version}")
                                    if (mod.formats.isNotEmpty()) add(mod.formats.joinToString("/"))
                                    addAll(mod.capabilities)
                                }.distinct().joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(meta, fontSize = 11.5.sp, color = colors.tertiaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if (idx != loaded.modules.lastIndex) {
                            Hairline(startIndent = 34.dp, color = colors.panelSeparator)
                        }
                    }
                }
            }
            null -> Unit
        }

        probe?.let { ProbeResultCard(it) }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = if (preview == null) ::fetchManifest else onClose,
                enabled = !fetching && !saving && !testing && !installing,
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text(if (preview == null) (if (fetching) stringResource(R.string.lossless_checking) else stringResource(R.string.lossless_fetch)) else stringResource(R.string.lossless_cancel), color = colors.label)
            }
            when (val loaded = preview) {
                is ExtensionPreview.HttpAddon -> {
                    Button(
                        onClick = { onAdd(loaded.manifestUrl, loaded.manifest, tokenInput, makePriority, allowLocalHttp) },
                        enabled = !saving && !testing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent,
                        ),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text(stringResource(R.string.lossless_add_addon))
                    }
                }
                is ExtensionPreview.JsPack -> {
                    Button(
                        onClick = { installSelectedPack(loaded) },
                        enabled = !saving && !installing && selectedIds.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent,
                        ),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text(if (installing) stringResource(R.string.lossless_installing) else stringResource(R.string.lossless_install, selectedIds.size))
                    }
                }
                null -> Unit
            }
        }
    }
}

@Composable
private fun SourceEditorSheetContent(
    initial: ProviderSettings,
    isExisting: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    health: SourceHealthSnapshot?,
    saving: Boolean,
    onMove: (Int) -> Unit,
    onSave: (ProviderSettings) -> Unit,
    onResetHealth: () -> Unit,
    onPersistRefreshedModule: (ProviderSettings) -> Unit,
    onRequestDelete: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val colors = Liquid.colors
    val scope = rememberCoroutineScope()
    var draft by remember(initial) { mutableStateOf(initial) }
    var refreshing by remember { mutableStateOf(false) }
    var refreshNote by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var probe by remember { mutableStateOf<SourceProbeResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.panelSeparator,
        focusedTextColor = colors.label,
        unfocusedTextColor = colors.label,
        focusedLabelColor = colors.accent,
        unfocusedLabelColor = colors.secondaryLabel,
        cursorColor = colors.accent,
    )

    fun refreshManifest() {
        if (refreshing || saving) return
        refreshing = true
        error = null
        refreshNote = null
        probe = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    fetchAddonManifest(draft.endpoint, draft.secret, draft.allowInsecureLocal, draft.proxySpec())
                }
            }.onSuccess { (finalUrl, manifest) ->
                val defaults = defaultAddonSettingValues(manifest.settings)
                val validKeys = manifest.settings.map { it.key }.toSet()
                draft = draft.copy(
                    endpoint = finalUrl.toString(),
                    name = draft.name.ifBlank { manifest.name },
                    addonVersion = manifest.version,
                    addonDescription = manifest.description,
                    addonAllowDownloads = manifest.allowDownloads,
                    addonCheckValidLossless = manifest.checkValidLossless,
                    addonFormats = manifest.formats,
                    addonCapabilities = manifest.capabilities,
                    addonSettingsSchema = manifest.settings,
                    addonSettings = defaults + draft.addonSettings.filterKeys { it in validKeys },
                )
                refreshNote = if (manifest.version.isNotBlank()) context.getString(R.string.lossless_manifest_refreshed_v, manifest.version) else context.getString(R.string.lossless_manifest_refreshed)
            }.onFailure { error = it.message?.removePrefix("Catalogue ")?.take(140) ?: context.getString(R.string.lossless_couldnt_refresh_manifest) }
            refreshing = false
        }
    }

    fun runTest() {
        if (testing || saving) return
        testing = true
        probe = null
        scope.launch {
            probe = withContext(Dispatchers.IO) {
                if (draft.type == SourceType.JsModule) {
                    probeJsModule(draft, File(context.noBackupFilesDir, "js-modules"))
                } else {
                    probeLosslessSource(draft)
                }
            }
            testing = false
        }
    }

    fun refreshJsModule() {
        if (refreshing || saving || draft.type != SourceType.JsModule) return
        val scriptUrl = draft.jsModuleUrl.ifBlank { draft.endpoint }
        refreshing = true
        error = null
        refreshNote = null
        probe = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val sha = downloadAndSaveJsModule(
                        entry = JsModuleEntry(id = draft.id, name = draft.name, downloadUrl = scriptUrl),
                        sourceId = draft.id,
                        modulesDir = File(context.noBackupFilesDir, "js-modules"),
                        bearerToken = draft.secret,
                        allowInsecureLocal = draft.allowInsecureLocal,
                        proxy = draft.proxySpec(),
                    )
                    sha
                }
            }.onSuccess { sha ->
                val updatedDraft = draft.copy(jsModuleUrl = scriptUrl, jsModuleSha256 = sha)
                draft = updatedDraft
                if (isExisting) onPersistRefreshedModule(updatedDraft)
                refreshNote = context.getString(R.string.lossless_module_updated_and_verified)
            }.onFailure { error = it.message?.take(140) ?: context.getString(R.string.lossless_couldnt_update_module) }
            refreshing = false
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = if (isExisting) draft.name.ifBlank { draft.type.label } else draft.type.label,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = colors.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (isExisting && health != null && health.state != SourceHealthState.Idle) {
            val statusColor = when (health.state) {
                SourceHealthState.Healthy -> if (colors.isDark) Color(0xFF30D158) else Color(0xFF1F7A3E)
                SourceHealthState.Cooldown -> colors.destructive
                else -> colors.secondaryLabel
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.quaternaryFill)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = buildString {
                        append(stringResource(health.state.label))
                        health.lastLatencyMs?.let { append(" · $it ms") }
                        health.detail?.let { append(" · $it") }
                    },
                    fontSize = 12.5.sp,
                    color = statusColor,
                    modifier = Modifier.weight(1f),
                )
                if (health.state == SourceHealthState.Cooldown) {
                    TextButton(onClick = onResetHealth) {
                        Text(stringResource(R.string.lossless_reset), color = colors.accent)
                    }
                }
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.quaternaryFill),
        ) {
            SettingsToggleRow(
                title = stringResource(R.string.lossless_enabled),
                checked = draft.enabled,
                onCheckedChange = { draft = draft.copy(enabled = it) },
            )
            SettingsToggleRow(
                title = stringResource(R.string.lossless_priority_for_lossless),
                subtitle = stringResource(R.string.lossless_run_ahead_of_unpinned_sources),
                checked = draft.priorityPinned,
                onCheckedChange = { draft = draft.copy(priorityPinned = it) },
                divider = true,
            )
            SettingsChoiceRow(
                title = stringResource(R.string.lossless_proxy_3),
                options = SourceProxyMode.entries,
                selected = draft.proxyMode,
                label = { it.label },
                onSelect = { draft = draft.copy(proxyMode = it) },
                divider = isExisting && (canMoveUp || canMoveDown),
            )
            if (isExisting) {
                if (canMoveUp || canMoveDown) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onMove(-1) },
                            enabled = !saving && canMoveUp,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.lossless_move_up), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onMove(1) },
                            enabled = !saving && canMoveDown,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.lossless_move_down), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        if (draft.proxyMode == SourceProxyMode.Custom) {
            OutlinedTextField(
                value = draft.customProxyUrl,
                onValueChange = { draft = draft.copy(customProxyUrl = it) },
                singleLine = true,
                label = { Text(stringResource(R.string.lossless_proxy_host_port)) },
                placeholder = { Text("127.0.0.1:7890 or socks5://host:1080") },
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (!draft.builtin && draft.directoryAlbum == null) {
            OutlinedTextField(
                value = draft.name,
                onValueChange = { draft = draft.copy(name = it.take(48)) },
                singleLine = true,
                label = { Text(stringResource(R.string.lossless_display_name)) },
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = if (draft.type == SourceType.JsModule) draft.jsModuleUrl.ifBlank { draft.endpoint } else draft.endpoint,
                onValueChange = {
                    val trimmed = it.replace(Regex("[\\r\\n]+"), "").trim()
                    draft = when {
                        draft.type == SourceType.JsModule -> {
                            val currentUrl = draft.jsModuleUrl.ifBlank { draft.endpoint }
                            if (trimmed != currentUrl) {
                                draft.copy(
                                    jsModuleUrl = trimmed,
                                    endpoint = if (draft.endpoint == currentUrl) trimmed else draft.endpoint,
                                    jsModuleSha256 = "",
                                    secret = "",
                                )
                            } else draft
                        }
                        draft.type == SourceType.Addon && trimmed != draft.endpoint -> {
                            draft.copy(
                                endpoint = trimmed,
                                secret = "",
                                addonVersion = "",
                                addonDescription = "",
                                addonFormats = emptyList(),
                                addonCapabilities = emptyList(),
                                addonSettingsSchema = emptyList(),
                                addonSettings = emptyMap(),
                            )
                        }
                        else -> draft.copy(endpoint = trimmed, secret = "")
                    }
                    probe = null
                    refreshNote = null
                    error = null
                },
                singleLine = true,
                maxLines = 1,
                label = {
                    Text(
                        when (draft.type) {
                            SourceType.JsModule -> stringResource(R.string.lossless_module_js_url)
                            SourceType.Addon -> stringResource(R.string.lossless_manifest_url)
                            else -> stringResource(R.string.lossless_https_url)
                        },
                    )
                },
                colors = fieldColors,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            if (draft.type == SourceType.Subsonic) {
                OutlinedTextField(
                    value = draft.user,
                    onValueChange = { draft = draft.copy(user = it) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.lossless_username)) },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            OutlinedTextField(
                value = draft.secret,
                onValueChange = { draft = draft.copy(secret = it) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                label = {
                    Text(
                        when (draft.type) {
                            SourceType.Subsonic -> stringResource(R.string.lossless_password)
                            SourceType.Jellyfin -> stringResource(R.string.lossless_access_token)
                            else -> stringResource(R.string.lossless_bearer_token_optional)
                        },
                    )
                },
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
            if (draft.type == SourceType.JsModule) {
                OutlinedButton(
                    onClick = ::refreshJsModule,
                    enabled = !refreshing && !saving,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (refreshing) stringResource(R.string.lossless_updating_module) else stringResource(R.string.lossless_refresh_module), color = colors.label)
                }
                refreshNote?.let {
                    Text(
                        text = it,
                        style = LiquidTypography.footnote,
                        color = if (colors.isDark) Color(0xFF30D158) else Color(0xFF1F7A3E),
                    )
                }
                Text(
                    text = buildList {
                        add(stringResource(R.string.lossless_quickjs_sandbox_24_mb_cap))
                        if (draft.jsModuleAuthor.isNotBlank()) add(stringResource(R.string.lossless_by, draft.jsModuleAuthor))
                        if (draft.addonVersion.isNotBlank()) add("v${draft.addonVersion}")
                        add(if (draft.addonAllowDownloads) stringResource(R.string.lossless_downloads_allowed) else stringResource(R.string.lossless_streaming_only))
                    }.joinToString(" · "),
                    style = LiquidTypography.footnote,
                    color = colors.secondaryLabel,
                )
            } else if (draft.type == SourceType.Addon) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.quaternaryFill),
                ) {
                    SettingsToggleRow(
                        title = stringResource(R.string.lossless_allow_local_http_lan),
                        subtitle = stringResource(R.string.lossless_loopback_192_168_x_x_10),
                        checked = draft.allowInsecureLocal,
                        onCheckedChange = { draft = draft.copy(allowInsecureLocal = it) },
                        divider = false,
                    )
                }
                OutlinedButton(
                    onClick = ::refreshManifest,
                    enabled = !refreshing && !saving && normalizeAddonManifestUrl(draft.endpoint, draft.allowInsecureLocal) != null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (refreshing) stringResource(R.string.lossless_refreshing_manifest) else stringResource(R.string.lossless_refresh_manifest), color = colors.label)
                }
                refreshNote?.let {
                    Text(
                        text = it,
                        style = LiquidTypography.footnote,
                        color = if (colors.isDark) Color(0xFF30D158) else Color(0xFF1F7A3E),
                    )
                }
                Text(
                    text = buildList {
                        if (draft.addonVersion.isNotBlank()) add(stringResource(R.string.lossless_version, draft.addonVersion))
                        add(if (draft.addonAllowDownloads) stringResource(R.string.lossless_downloads_allowed) else stringResource(R.string.lossless_streaming_only))
                        if (draft.addonCheckValidLossless) add(stringResource(R.string.lossless_requires_wired_usb_hdmi_output))
                    }.joinToString(" · "),
                    style = LiquidTypography.footnote,
                    color = colors.secondaryLabel,
                )
                if (draft.addonSettingsSchema.isNotEmpty()) {
                    Text(stringResource(R.string.lossless_addon_settings), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.secondaryLabel)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.quaternaryFill),
                    ) {
                        draft.addonSettingsSchema.forEachIndexed { idx, spec ->
                            val currentValue = draft.addonSettings[spec.key] ?: spec.default
                            val last = idx == draft.addonSettingsSchema.lastIndex
                            when {
                                spec.type == "boolean" || spec.type == "checkbox" || spec.type == "toggle" -> {
                                    val checked = currentValue.equals("true", true) || currentValue == "1"
                                    SettingsToggleRow(
                                        title = spec.label,
                                        checked = checked,
                                        onCheckedChange = { on ->
                                            draft = draft.copy(
                                                addonSettings = draft.addonSettings + (spec.key to if (on) "true" else "false"),
                                            )
                                        },
                                        divider = !last,
                                    )
                                }
                                spec.type == "select" && spec.options.isNotEmpty() -> {
                                    val selectedOption = spec.options.firstOrNull { it.value == currentValue }
                                        ?: spec.options.first()
                                    SettingsChoiceRow(
                                        title = spec.label,
                                        options = spec.options,
                                        selected = selectedOption,
                                        label = { it.label },
                                        onSelect = { opt ->
                                            draft = draft.copy(addonSettings = draft.addonSettings + (spec.key to opt.value))
                                        },
                                        divider = !last,
                                    )
                                }
                                else -> {
                                    Box(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                        OutlinedTextField(
                                            value = currentValue,
                                            onValueChange = { value ->
                                                draft = draft.copy(
                                                    addonSettings = draft.addonSettings + (spec.key to value.take(128)),
                                                )
                                            },
                                            singleLine = true,
                                            visualTransformation = if (spec.type == "password") PasswordVisualTransformation() else VisualTransformation.None,
                                            label = { Text(spec.label) },
                                            colors = fieldColors,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = if (draft.type == SourceType.Api) {
                        stringResource(R.string.lossless_enter_a_search_endpoint_get_sends)
                    } else {
                        stringResource(R.string.lossless_use_your_servers_base_url_with)
                    },
                    style = LiquidTypography.footnote,
                    color = colors.secondaryLabel,
                )
            }
        }

        OutlinedButton(
            onClick = ::runTest,
            enabled = !testing && !saving && draft.valid(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (testing) stringResource(R.string.lossless_testing_source) else stringResource(R.string.lossless_test_source), color = colors.label)
        }

        probe?.let { ProbeResultCard(it) }

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.quaternaryFill),
        ) {
            SettingsSliderRow(
                title = stringResource(R.string.lossless_lookup_timeout),
                value = draft.seconds.toFloat(),
                onValueChange = { draft = draft.copy(seconds = it.roundToInt()) },
                valueRange = 6f..20f,
                steps = 13,
                valueLabel = stringResource(R.string.lossless_s, draft.seconds),
                divider = false,
            )
        }

        if (error != null) {
            Text(error.orEmpty(), style = LiquidTypography.footnote, color = colors.destructive)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onClose,
                enabled = !saving,
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text(stringResource(R.string.lossless_cancel), color = colors.label)
            }
            Button(
                onClick = { onSave(draft) },
                enabled = !saving && !refreshing && !testing && draft.valid(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text(stringResource(R.string.lossless_save))
            }
        }

        if (isExisting && !draft.builtin) {
            TextButton(
                onClick = onRequestDelete,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.lossless_remove_source), color = colors.destructive)
            }
        }
    }
}

@Composable
private fun DirectoryContent(
    installed: List<ProviderSettings>,
    saving: Boolean,
    error: String?,
    install: (ProviderSettings) -> Unit,
) {
    val context = LocalContext.current
    val colors = Liquid.colors
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf<SourceType?>(null) }
    var reports by remember { mutableStateOf<Map<SourceType, String>>(emptyMap()) }
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.lossless_add_on_directory), color = colors.label, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text(
            stringResource(R.string.lossless_internet_archive_two_collections_on_one),
            color = colors.secondaryLabel,
            fontSize = 14.sp,
        )
        error?.let { Text(it, color = colors.destructive) }
        for (album in DirectoryAlbum.entries) {
            val existing = installed.firstOrNull { it.type == album.type }
            val busy = checking == album.type
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(album.type.label, color = colors.label, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(stringResource(album.description), color = colors.secondaryLabel, fontSize = 14.sp)
                Text(stringResource(R.string.lossless_sample_by, album.title, album.artist), color = colors.secondaryLabel, fontSize = 13.sp)
                reports[album.type]?.let { Text(it, color = colors.label, fontSize = 13.sp) }
                Button(
                    enabled = !saving && checking == null,
                    onClick = {
                        checking = album.type
                        val candidate = existing ?: ProviderSettings(type = album.type, seconds = 10)
                        scope.launch {
                            try {
                                val report = kotlinx.coroutines.withTimeoutOrNull(25_000L) {
                                    withContext(Dispatchers.IO) { probeLosslessSource(candidate) }
                                }
                                val message = when {
                                    report == null -> context.getString(R.string.lossless_check_timed_out_try_again_later)
                                    report.ok -> report.summary
                                    else -> context.getString(R.string.lossless_couldnt_verify_the_flac_sample_try)
                                }
                                reports = reports + (album.type to message)
                                if (report?.ok == true && existing == null) install(candidate)
                            } finally {
                                checking = null
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                ) {
                    Text(
                        when {
                            busy -> stringResource(R.string.lossless_checking_flac)
                            existing == null -> stringResource(R.string.lossless_install_2, album.type.label)
                            existing.enabled -> stringResource(R.string.lossless_installed_test_again)
                            else -> stringResource(R.string.lossless_installed_disabled_test_again)
                        },
                    )
                }
            }
        }
        Text(
            stringResource(R.string.lossless_manage_priority_disable_or_remove_installed),
            color = colors.secondaryLabel,
            fontSize = 13.sp,
        )
    }
}
