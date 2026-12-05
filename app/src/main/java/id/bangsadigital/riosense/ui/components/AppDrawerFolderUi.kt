package id.bangsadigital.riosense.ui.components

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.bangsadigital.riosense.launcher.IconStyler
import id.bangsadigital.riosense.launcher.InstalledAppsRepository
import id.bangsadigital.riosense.model.AppIconSize
import id.bangsadigital.riosense.model.InstalledAppInfo
import id.bangsadigital.riosense.model.ResolvedAppDrawerItem
import id.bangsadigital.riosense.ui.i18n.appStrings
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/**
 * Shared asynchronous app icon bitmap loader for App Drawer icons and mini folder previews.
 */
@Composable
internal fun AppIconBitmapImage(
    packageName: String,
    contentDescription: String,
    iconSizePx: Int = 128,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val iconStyle by IconStyler.style.collectAsState()
    val iconPack by IconStyler.iconPack.collectAsState()
    val cachedBitmap = remember(packageName, iconSizePx, iconStyle, iconPack) {
        InstalledAppsRepository.peekAppIconBitmap(context, packageName, iconSizePx)?.asImageBitmap()
    }
    val iconBitmap by produceState<ImageBitmap?>(
        initialValue = cachedBitmap,
        key1 = packageName,
        key2 = iconSizePx,
        key3 = iconStyle to iconPack
    ) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                InstalledAppsRepository
                    .getAppIconBitmap(context, packageName, iconSizePx)
                    ?.asImageBitmap()
            }
        }
    }

    if (iconBitmap != null) {
        Image(
            bitmap = iconBitmap!!,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(ObsidianColors.ObsidianPanel)
        )
    }
}

/**
 * Obsidian monochrome folder preview tile matching the active [AppIconSize], displaying a 2x2 grid
 * of up to 4 member app icons (extra apps beyond 4 are omitted from the preview).
 */
@Composable
fun AppFolderPreviewIcon(
    folder: ResolvedAppDrawerItem.Folder,
    iconSize: AppIconSize,
    isMergeTarget: Boolean = false,
    modifier: Modifier = Modifier
) {
    val previewApps = remember(folder.apps) { folder.apps.take(4) }
    val innerPad = when (iconSize) {
        AppIconSize.SMALL -> 3.dp
        AppIconSize.MEDIUM -> 4.dp
        AppIconSize.LARGE -> 5.dp
    }
    val cellGap = when (iconSize) {
        AppIconSize.SMALL -> 2.dp
        AppIconSize.MEDIUM -> 2.5.dp
        AppIconSize.LARGE -> 3.dp
    }
    val miniCorner = when (iconSize) {
        AppIconSize.SMALL -> 3.5.dp
        AppIconSize.MEDIUM -> 4.dp
        AppIconSize.LARGE -> 5.dp
    }
    val borderColor by animateColorAsState(
        targetValue = if (isMergeTarget) ObsidianColors.PureSilver.copy(alpha = 0.9f)
        else ObsidianColors.ObsidianSubBorder,
        animationSpec = tween(150),
        label = "folderBorder"
    )

    Box(
        modifier = modifier
            .size(iconSize.iconDp.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xC21D2330), Color(0xB811151E))
                )
            )
            .border(
                width = if (isMergeTarget) 1.4.dp else 0.85.dp,
                color = borderColor,
                shape = RoundedCornerShape(11.dp)
            )
            .padding(innerPad)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(cellGap)
        ) {
            for (r in 0 until 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(cellGap)
                ) {
                    for (c in 0 until 2) {
                        val idx = r * 2 + c
                        val app = previewApps.getOrNull(idx)
                        if (app != null) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(miniCorner))
                            ) {
                                AppIconBitmapImage(
                                    packageName = app.packageName,
                                    contentDescription = app.label,
                                    iconSizePx = 72,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            Spacer(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Centered Obsidian Glass modal showing all apps inside an opened [ResolvedAppDrawerItem.Folder],
 * supporting borderless inline auto-save renaming, app launching, and drag-out-of-modal ejection.
 */
@Composable
fun BoxScope.AppFolderModalOverlay(
    folder: ResolvedAppDrawerItem.Folder?,
    iconSize: AppIconSize,
    pinnedPackages: List<String>,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onRenameFolder: (folderId: String, newName: String) -> Unit,
    onRemoveAppFromFolder: (folderId: String, app: InstalledAppInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val s = appStrings()
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current

    // Keep last visible folder briefly so exit animation plays smoothly when closing
    var displayedFolder by remember { mutableStateOf(folder) }
    if (folder != null) {
        displayedFolder = folder
    }
    LaunchedEffect(folder) {
        if (folder == null && displayedFolder != null) {
            delay(220L)
            displayedFolder = null
        }
    }
    val activeFolder = folder ?: displayedFolder

    var draftName by remember(activeFolder?.id) { mutableStateOf(activeFolder?.name ?: "") }
    var isEditingName by remember(activeFolder?.id) { mutableStateOf(false) }
    var hasGainedNameFocus by remember(activeFolder?.id) { mutableStateOf(false) }

    LaunchedEffect(folder == null) {
        if (folder == null) {
            isEditingName = false
            hasGainedNameFocus = false
        }
    }

    LaunchedEffect(activeFolder?.name) {
        if (!isEditingName && activeFolder != null) {
            draftName = activeFolder.name
        }
    }

    val nameFocusRequester = remember { FocusRequester() }
    LaunchedEffect(isEditingName) {
        if (isEditingName) {
            hasGainedNameFocus = false
            delay(40L)
            runCatching { nameFocusRequester.requestFocus() }
        } else {
            hasGainedNameFocus = false
        }
    }

    var overlayCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var modalBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var draggedOutApp by remember { mutableStateOf<InstalledAppInfo?>(null) }
    var dragFingerInRoot by remember { mutableStateOf(Offset.Zero) }

    val isDraggedOutsideModal = remember(draggedOutApp, dragFingerInRoot, modalBoundsInRoot) {
        val bounds = modalBoundsInRoot
        draggedOutApp != null && bounds != null && !bounds.contains(dragFingerInRoot)
    }

    val commitFolderRename = {
        val f = activeFolder
        if (f != null) {
            val cleaned = draftName.trim()
            if (cleaned.isNotEmpty() && cleaned != f.name) {
                onRenameFolder(f.id, cleaned)
            } else {
                draftName = f.name
            }
        }
        isEditingName = false
        hasGainedNameFocus = false
        focusManager.clearFocus()
    }

    val isVisible = folder != null
    if (isVisible || activeFolder != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { overlayCoords = it }
        ) {
            // Animated dimmed backdrop scrim (tap outside to auto-save & close)
            AnimatedVisibility(
                visible = isVisible,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(150))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.68f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (isEditingName) commitFolderRename()
                            onDismiss()
                        }
                )
            }

            // Centered Obsidian folder modal card with spring enter/exit & smooth drag-out feedback
            val modalScale by animateFloatAsState(
                targetValue = if (isDraggedOutsideModal) 0.94f else 1f,
                animationSpec = spring(stiffness = 400f, dampingRatio = 0.82f),
                label = "folderModalScale"
            )
            val modalAlpha by animateFloatAsState(
                targetValue = if (draggedOutApp != null && isDraggedOutsideModal) 0.56f else 1f,
                animationSpec = tween(160),
                label = "folderModalAlpha"
            )
            val cols = if (iconSize == AppIconSize.LARGE) 3 else 4

            AnimatedVisibility(
                visible = isVisible && activeFolder != null,
                enter = fadeIn(tween(190)) + scaleIn(
                    initialScale = 0.88f,
                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f)
                ),
                exit = fadeOut(tween(150)) + scaleOut(
                    targetScale = 0.90f,
                    animationSpec = tween(150)
                ),
                modifier = Modifier.align(Alignment.Center)
            ) {
                val safeFolder = activeFolder ?: return@AnimatedVisibility
                Column(
                    modifier = Modifier
                        .widthIn(min = 320.dp, max = 460.dp)
                        .fillMaxWidth(0.56f)
                        .heightIn(max = 430.dp)
                        .graphicsLayer {
                            scaleX = modalScale
                            scaleY = modalScale
                            alpha = modalAlpha
                        }
                        .onGloballyPositioned { coords ->
                            modalBoundsInRoot = coords.boundsInRoot()
                        }
                        .shadow(
                            elevation = 28.dp,
                            shape = RoundedCornerShape(24.dp),
                            ambientColor = Color.Black,
                            spotColor = Color.Black
                        )
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xF7161B25), Color(0xF70F1219))
                            )
                        )
                        .border(
                            width = 0.85.dp,
                            color = ObsidianColors.ObsidianSubBorder,
                            shape = RoundedCornerShape(24.dp)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (isEditingName) commitFolderRename()
                        }
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    // Header: Clean borderless editable group title + pencil icon + app count
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (isEditingName) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp, horizontal = 2.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (draftName.isEmpty()) {
                                    Text(
                                        text = s.renameFolderHint,
                                        color = ObsidianColors.DimSilver,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                BasicTextField(
                                    value = draftName,
                                    onValueChange = { if (it.length <= 28) draftName = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = ObsidianColors.PureSilver,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    cursorBrush = SolidColor(ObsidianColors.PureSilver),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(
                                        onDone = { commitFolderRename() }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(nameFocusRequester)
                                        .onFocusChanged { state ->
                                            if (state.isFocused) {
                                                hasGainedNameFocus = true
                                            } else if (hasGainedNameFocus && isEditingName) {
                                                commitFolderRename()
                                            }
                                        }
                                )
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        draftName = safeFolder.name
                                        isEditingName = true
                                    }
                                    .padding(vertical = 2.dp, horizontal = 2.dp)
                            ) {
                                Text(
                                    text = safeFolder.name,
                                    color = ObsidianColors.PureSilver,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                // Crisp monochrome vector pencil icon
                                Canvas(modifier = Modifier.size(14.dp)) {
                                    val w = size.width
                                    val h = size.height
                                    val strokeW = 1.35.dp.toPx()
                                    val body = Path().apply {
                                        moveTo(w * 0.18f, h * 0.82f)
                                        lineTo(w * 0.23f, h * 0.58f)
                                        lineTo(w * 0.68f, h * 0.13f)
                                        lineTo(w * 0.87f, h * 0.32f)
                                        lineTo(w * 0.42f, h * 0.77f)
                                        close()
                                    }
                                    drawPath(
                                        path = body,
                                        color = ObsidianColors.MutedSilver,
                                        style = Stroke(
                                            width = strokeW,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                    drawLine(
                                        color = ObsidianColors.MutedSilver,
                                        start = Offset(w * 0.56f, h * 0.25f),
                                        end = Offset(w * 0.75f, h * 0.44f),
                                        strokeWidth = strokeW,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }

                        Text(
                            text = s.folderItemCount(safeFolder.apps.size),
                            color = ObsidianColors.DimSilver,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(start = 2.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Scrollable grid of folder member apps
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(cols),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                    ) {
                        items(safeFolder.apps, key = { it.packageName }) { app ->
                            val isPinned = pinnedPackages.contains(app.packageName)
                            val isBeingDraggedOut = draggedOutApp?.packageName == app.packageName
                            val tileAlpha by animateFloatAsState(
                                targetValue = if (isBeingDraggedOut) 0.16f else 1f,
                                animationSpec = tween(140),
                                label = "folderTileAlpha"
                            )
                            val currentFolderState by rememberUpdatedState(safeFolder)
                            var itemCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer { alpha = tileAlpha },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(iconSize.iconDp.dp)
                                        .onGloballyPositioned { itemCoords = it }
                                        .pointerInput(safeFolder.id, app.packageName) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                val pointerId = down.id
                                                val downPos = down.position
                                                val touchSlop = viewConfiguration.touchSlop
                                                val longPressMs = minOf(viewConfiguration.longPressTimeoutMillis, 340L)
                                                val deadline = SystemClock.uptimeMillis() + longPressMs
                                                var liftedEarly = false
                                                var movedPastSlop = false

                                                while (true) {
                                                    val remaining = deadline - SystemClock.uptimeMillis()
                                                    if (remaining <= 0L) break
                                                    val event = withTimeoutOrNull(remaining) { awaitPointerEvent() } ?: break
                                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                                    if (!change.pressed) {
                                                        liftedEarly = true
                                                        change.consume()
                                                        break
                                                    }
                                                    if ((change.position - downPos).getDistance() > touchSlop) {
                                                        movedPastSlop = true
                                                        break
                                                    }
                                                }

                                                if (liftedEarly) {
                                                    if (isEditingName) commitFolderRename()
                                                    onLaunchApp(app)
                                                    return@awaitEachGesture
                                                }

                                                if (movedPastSlop) {
                                                    return@awaitEachGesture
                                                }

                                                // Long-press held -> drag app outside modal to remove from group
                                                if (isEditingName) commitFolderRename()
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                draggedOutApp = app
                                                dragFingerInRoot = itemCoords?.localToRoot(downPos) ?: Offset.Zero
                                                try {
                                                    while (true) {
                                                        val event = awaitPointerEvent()
                                                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                                        change.consume()
                                                        dragFingerInRoot = itemCoords?.localToRoot(change.position) ?: dragFingerInRoot
                                                        if (!change.pressed) {
                                                            val droppedOutside = modalBoundsInRoot?.contains(dragFingerInRoot) == false
                                                            if (droppedOutside) {
                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                onRemoveAppFromFolder(currentFolderState.id, app)
                                                            }
                                                            break
                                                        }
                                                    }
                                                } finally {
                                                    draggedOutApp = null
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(11.dp))
                                    ) {
                                        AppIconBitmapImage(
                                            packageName = app.packageName,
                                            contentDescription = app.label,
                                            iconSizePx = 128,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    if (isPinned) {
                                        val pinSizeDp = when (iconSize) {
                                            AppIconSize.SMALL -> 17.dp
                                            AppIconSize.MEDIUM -> 20.dp
                                            AppIconSize.LARGE -> 23.dp
                                        }
                                        val pinOffsetDp = when (iconSize) {
                                            AppIconSize.SMALL -> 4.dp
                                            AppIconSize.MEDIUM -> 5.dp
                                            AppIconSize.LARGE -> 6.dp
                                        }
                                        TiltedPinVectorIcon(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .offset(x = pinOffsetDp, y = -pinOffsetDp)
                                                .size(pinSizeDp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = app.label,
                                    color = ObsidianColors.PureSilver,
                                    fontSize = iconSize.labelSp.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Floating drag ghost when pulling an app outside the folder modal
            val ghostApp = draggedOutApp
            val overlayPos = remember(ghostApp, dragFingerInRoot, overlayCoords) {
                val rootCoords = overlayCoords
                if (ghostApp != null && rootCoords != null && rootCoords.isAttached) {
                    val rootOrigin = rootCoords.localToRoot(Offset.Zero)
                    dragFingerInRoot - rootOrigin
                } else null
            }
            var ghostLifted by remember(ghostApp?.packageName) { mutableStateOf(false) }
            LaunchedEffect(ghostApp?.packageName) {
                ghostLifted = ghostApp != null
            }
            val ghostScale by animateFloatAsState(
                targetValue = if (ghostLifted) 1.14f else 1.0f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                label = "folderGhostScale"
            )
            val ghostLiftPx by animateFloatAsState(
                targetValue = if (ghostLifted) with(density) { 10.dp.toPx() } else 0f,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 460f),
                label = "folderGhostLift"
            )
            if (ghostApp != null && overlayPos != null) {
                val iconPx = with(density) { iconSize.iconDp.dp.toPx() }
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (overlayPos.x - iconPx / 2f).roundToInt(),
                                y = (overlayPos.y - iconPx / 2f - ghostLiftPx).roundToInt()
                            )
                        }
                        .size(iconSize.iconDp.dp)
                        .graphicsLayer {
                            scaleX = ghostScale
                            scaleY = ghostScale
                        }
                        .shadow(18.dp, RoundedCornerShape(11.dp))
                        .clip(RoundedCornerShape(11.dp))
                ) {
                    AppIconBitmapImage(
                        packageName = ghostApp.packageName,
                        contentDescription = ghostApp.label,
                        iconSizePx = 128,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
