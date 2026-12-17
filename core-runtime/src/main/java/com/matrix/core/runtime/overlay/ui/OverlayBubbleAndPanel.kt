package com.matrix.core.runtime.overlay.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.matrix.core.api.overlay.AlertSeverity
import com.matrix.core.api.overlay.OverlayAction
import com.matrix.core.api.overlay.OverlayState
import com.matrix.core.api.overlay.VisualAlert
import kotlinx.coroutines.flow.StateFlow

@Composable
fun OverlayBubbleAndPanel(
    stateFlow: StateFlow<OverlayState>,
    onActionClick: (String) -> Unit,
    onCloseClick: () -> Unit,
    onExpandChange: (Boolean) -> Unit = {},
    onDrag: (Float, Float) -> Unit
) {
    val state by stateFlow.collectAsState()
    var isExpanded by remember { mutableStateOf(false) }
    var isCalibrating by remember { mutableStateOf(false) }

    if (isCalibrating) {
        // Modo Calibração: Menu de parâmetros e slider vertical móvel único
        OverlayTrajectoryCalibrationView(
            state = state,
            onClose = {
                isCalibrating = false
                onExpandChange(false)
            },
            onSaveParams = { y, x, dur, sy, sx ->
                onActionClick("action_save_custom_params:y=$y,x=$x,dur=$dur,sy=$sy,sx=$sx")
                isCalibrating = false
                onExpandChange(false)
            }
        )
    } else if (isExpanded) {
        // Modo Expandido: Modal centralizado em tela cheia com fundo translúcido escurecido
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x77000000))
                .clickable {
                    isExpanded = false
                    onExpandChange(false)
                },
            contentAlignment = Alignment.Center
        ) {
            OverlayExpandedPanel(
                state = state,
                onCollapse = {
                    isExpanded = false
                    onExpandChange(false)
                },
                onDrag = onDrag,
                onActionClick = { actionId ->
                    if (actionId == "action_open_calibration") {
                        isExpanded = false
                        isCalibrating = true
                        onExpandChange(true)
                    } else {
                        // Só fecha automaticamente o painel ao disparar a pokebola!
                        if (actionId == "action_test_throw") {
                            isExpanded = false
                            onExpandChange(false)
                        }
                        onActionClick(actionId)
                    }
                },
                onCloseClick = {
                    isExpanded = false
                    onExpandChange(false)
                    onCloseClick()
                }
            )
        }
    } else {
        // Modo Colapsado: Barra flutuante compacta posicionada livremente pelo usuário
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(4.dp)
        ) {
            // Atalho Rápido 1-Toque: Dispara o arremesso de Curvaball instantaneamente!
            val primaryAction = state.actionsAvailable.firstOrNull { it.actionId == "action_test_throw" }
            if (primaryAction != null) {
                Surface(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { onActionClick(primaryAction.actionId) },
                    color = Color(0xFF7C4DFF),
                    shadowElevation = 8.dp,
                    shape = CircleShape
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "⚡",
                            color = Color.White,
                            fontSize = 22.sp
                        )
                    }
                }
            }

            // Ícone da Insígnia Principal (Permite Arraste e Toque com detecção inteligente)
            OverlayFloatingBubble(
                isExpanded = false,
                isConnected = state.isGameConnected,
                hasAlerts = state.activeAlerts.isNotEmpty(),
                onDrag = onDrag,
                onClick = {
                    isExpanded = true
                    onExpandChange(true)
                }
            )
        }
    }
}

@Composable
fun OverlayFloatingBubble(
    isExpanded: Boolean,
    isConnected: Boolean,
    hasAlerts: Boolean,
    onDrag: (Float, Float) -> Unit,
    onClick: () -> Unit
) {
    val bubbleColor = when {
        hasAlerts -> Color(0xFFE53935)
        isConnected -> Color(0xFF00E676)
        else -> Color(0xFF757575)
    }

    Surface(
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var isDrag = false
                    var totalDist = 0f

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (!isDrag) {
                                onClick()
                            }
                            break
                        }
                        val dx = change.position.x - change.previousPosition.x
                        val dy = change.position.y - change.previousPosition.y
                        totalDist += Math.abs(dx) + Math.abs(dy)

                        if (!isDrag && totalDist > 12f) {
                            isDrag = true
                        }

                        if (isDrag) {
                            change.consume()
                            onDrag(dx, dy)
                        }
                    }
                }
            },
        color = Color(0xEE181825),
        shadowElevation = 8.dp,
        shape = CircleShape
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(bubbleColor)
            )
            Text(
                text = if (isExpanded) "✕" else "🎮",
                color = Color.Black,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
fun OverlayExpandedPanel(
    state: OverlayState,
    onCollapse: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onActionClick: (String) -> Unit,
    onCloseClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(320.dp)
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        colors = CardDefaults.cardColors(containerColor = Color(0xF8181825)),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Barra superior de arraste (Drag Handle)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onDrag(dragAmount.x, dragAmount.y)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0x44FFFFFF))
                )
            }
            // Cabeçalho
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = state.title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = if (state.isGameConnected) "Acessibilidade Ativa ✓" else "Aguardando Permissão...",
                        color = if (state.isGameConnected) Color(0xFF00E676) else Color(0xFFFFB74D),
                        fontSize = 11.sp
                    )
                }
                Text(
                    text = "Minimizar",
                    color = Color(0xFF82AAFF),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onCollapse)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Alertas Ativos
            if (state.activeAlerts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                state.activeAlerts.forEach { alert ->
                    AlertBanner(alert = alert)
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }

            // Métricas / Status em Linhas Limpas
            if (state.metrics.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                state.metrics.forEach { metric ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 1.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = metric.label, color = Color(0xFFB0BEC5), fontSize = 12.sp)
                        Text(
                            text = "${metric.value} ${metric.unit ?: ""}".trim(),
                            color = if (metric.isHighlighted) Color(0xFFFFD54F) else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // Ações com Ícones Grandes e Layout Espaçoso (Sem quebra de texto)
            if (state.actionsAvailable.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))

                // Botão de Disparo Principal Destacado
                val primaryAction = state.actionsAvailable.firstOrNull { it.actionId == "action_test_throw" }
                if (primaryAction != null) {
                    Button(
                        onClick = { onActionClick(primaryAction.actionId) },
                        enabled = primaryAction.isEnabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C4DFF))
                    ) {
                        Text(text = "⚡  DISPARAR CURVABALL", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Demais Ações em Linhas de Cartões Espaçosos
                val secondaryActions = state.actionsAvailable.filter { it.actionId != "action_test_throw" }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    secondaryActions.forEach { action ->
                        ActionCardButton(
                            action = action,
                            onClick = { onActionClick(action.actionId) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onCloseClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0x22FF5252)),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(text = "Encerrar Assistente", fontSize = 11.sp, color = Color(0xFFFF8A80))
            }
        }
    }
}

@Composable
fun ActionCardButton(
    action: OverlayAction,
    onClick: () -> Unit
) {
    // Escolhe ícone temático conforme a ação
    val icon = when {
        action.actionId.contains("preset") -> "🎯"
        action.actionId.contains("calibration") -> "🎛️"
        action.actionId.contains("autocatch") -> "🤖"
        action.actionId.contains("scan") -> "🔍"
        else -> "⚙️"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        color = Color(0xFF252538),
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = icon, fontSize = 16.sp)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = action.label,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp
                )
            }
            Text(
                text = if (action.actionId.contains("calibration")) "Calibrar ›" else "Alterar ›",
                color = Color(0xFF82AAFF),
                fontSize = 11.sp
            )
        }
    }
}

@Composable
fun AlertBanner(alert: VisualAlert) {
    val bgColor = when (alert.severity) {
        AlertSeverity.CRITICAL -> Color(0x40E53935)
        AlertSeverity.WARNING -> Color(0x40FB8C00)
        AlertSeverity.SUCCESS -> Color(0x4043A047)
        AlertSeverity.INFO -> Color(0x400288D1)
    }
    val borderColor = when (alert.severity) {
        AlertSeverity.CRITICAL -> Color(0xFFE53935)
        AlertSeverity.WARNING -> Color(0xFFFB8C00)
        AlertSeverity.SUCCESS -> Color(0xFF43A047)
        AlertSeverity.INFO -> Color(0xFF0288D1)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .padding(8.dp)
    ) {
        Column {
            Text(
                text = alert.title,
                color = borderColor,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
            Text(
                text = alert.message,
                color = Color.White,
                fontSize = 11.sp
            )
        }
    }
}

enum class CalibrationParam(val label: String, val icon: String, val description: String) {
    ANGLE("Ângulo de Abertura (X)", "↗️", "Offset lateral para o arremesso"),
    HEIGHT("Altura / Alcance (Y)", "↕️", "Distância e impulsão vertical"),
    SPEED("Velocidade do Lançamento", "⚡", "Tempo do swipe (ms)"),
    DRAG_LEFT("Arrasto para Esquerda (X)", "⬅️", "Desloca a Pokébola para a esquerda"),
    BASE_DESCENT("Descida na Base (Y)", "⬇️", "Altura de repouso e giro da Pokébola")
}

@Composable
fun VerticalCalibrationSlider(
    progress: Float,
    onProgressChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = Color(0xFF00E5FF)
) {
    Box(
        modifier = modifier
            .width(52.dp)
            .height(170.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val h = size.height.toFloat()
                        if (h > 0) {
                            val newProg = (1f - (offset.y / h)).coerceIn(0f, 1f)
                            onProgressChange(newProg)
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val h = size.height.toFloat()
                        if (h > 0) {
                            val newProg = (1f - (change.position.y / h)).coerceIn(0f, 1f)
                            onProgressChange(newProg)
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        val safeProg = progress.coerceIn(0f, 1f)

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val centerX = w / 2f
            val thumbRadius = 12.dp.toPx()
            val trackWidth = 7.dp.toPx()

            // Invert Y: top is max (progress = 1), bottom is min (progress = 0)
            val thumbY = (1f - safeProg) * (h - 2 * thumbRadius) + thumbRadius

            // Track background
            drawLine(
                color = Color(0x44FFFFFF),
                start = Offset(centerX, thumbRadius),
                end = Offset(centerX, h - thumbRadius),
                strokeWidth = trackWidth,
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )

            // Active track (from bottom to thumb)
            drawLine(
                color = activeColor,
                start = Offset(centerX, h - thumbRadius),
                end = Offset(centerX, thumbY),
                strokeWidth = trackWidth,
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )

            // Glow around thumb
            drawCircle(
                color = activeColor.copy(alpha = 0.35f),
                radius = thumbRadius * 1.6f,
                center = Offset(centerX, thumbY)
            )

            // Outer thumb
            drawCircle(
                color = Color.White,
                radius = thumbRadius,
                center = Offset(centerX, thumbY)
            )

            // Inner thumb dot
            drawCircle(
                color = activeColor,
                radius = thumbRadius * 0.55f,
                center = Offset(centerX, thumbY)
            )
        }
    }
}

@Composable
private fun CalibrationMenuItem(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0x22FFFFFF),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(text = subtitle, color = Color(0xFFB0BEC5), fontSize = 11.sp)
            }
            Text(text = "›", color = Color(0xFF82AAFF), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun OverlayTrajectoryCalibrationView(
    state: OverlayState,
    onClose: () -> Unit,
    onSaveParams: (releaseY: Float, releaseXOffset: Float, swipeDuration: Long, startY: Float, startX: Float) -> Unit
) {
    val initialStartX = (state.extraData["startX"] as? Number)?.toFloat() ?: 0.25f
    val initialStartY = (state.extraData["startY"] as? Number)?.toFloat() ?: 0.92f
    val initialY = (state.extraData["releaseY"] as? Number)?.toFloat() ?: 0.38f
    val initialXOffset = (state.extraData["releaseXOffset"] as? Number)?.toFloat() ?: 0.22f
    val initialDuration = (state.extraData["swipeDuration"] as? Number)?.toLong()?.coerceIn(70L, 150L) ?: 110L

    var startX by remember { mutableStateOf(initialStartX) }
    var startY by remember { mutableStateOf(initialStartY) }
    var releaseY by remember { mutableStateOf(initialY) }
    var releaseXOffset by remember { mutableStateOf(initialXOffset) }
    var swipeDuration by remember { mutableStateOf(initialDuration) }

    var activeParam by remember { mutableStateOf<CalibrationParam?>(null) }
    var offsetX by remember { mutableFloatStateOf(24f) }
    var offsetY by remember { mutableFloatStateOf(140f) }

    val labelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textSize = 30f
            color = android.graphics.Color.WHITE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(6f, 0f, 2f, android.graphics.Color.BLACK)
        }
    }
    val detailPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textSize = 24f
            color = android.graphics.Color.parseColor("#E0E0E0")
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            setShadowLayer(4f, 0f, 1f, android.graphics.Color.BLACK)
        }
    }
    val highlightCyanPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textSize = 26f
            color = android.graphics.Color.parseColor("#00E5FF")
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(6f, 0f, 2f, android.graphics.Color.BLACK)
        }
    }
    val highlightPurplePaint = remember {
        Paint().apply {
            isAntiAlias = true
            textSize = 26f
            color = android.graphics.Color.parseColor("#B388FF")
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(6f, 0f, 2f, android.graphics.Color.BLACK)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // --- VISUALIZAÇÃO GRÁFICA DO GESTO (APENAS ATÉ O PONTO DE SOLTURA) ---
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // 1. Ponto de Repouso / Origem da Pokébola
            val restX = 0.50f * w
            val restY = 0.89f * h

            // 2. Base e Âncora do Spin
            val anchorX = startX * w
            val anchorY = startY * h
            val spinRadius = 0.08f * w
            val spinEdgeX = anchorX + spinRadius
            val spinEdgeY = anchorY

            // 3. Ponto de Soltura (Fim absoluto do traçado - nada desenhado além daqui)
            val targetReleaseX = (0.50f + releaseXOffset) * w
            val targetReleaseY = releaseY * h

            // Linha Guia de Altura (Horizontal tracejada no nível de soltura)
            drawLine(
                color = Color(0x997C4DFF),
                start = Offset(0f, targetReleaseY),
                end = Offset(w, targetReleaseY),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
            )
            drawContext.canvas.nativeCanvas.drawText(
                "↕ Altura Soltura: ${(releaseY * 100).toInt()}%",
                16.dp.toPx(),
                targetReleaseY - 8.dp.toPx(),
                highlightPurplePaint
            )

            // Linha Guia de Ângulo (Vertical tracejada a partir do ponto de soltura para baixo)
            drawLine(
                color = Color(0x6600E5FF),
                start = Offset(targetReleaseX, targetReleaseY),
                end = Offset(targetReleaseX, (targetReleaseY + 140.dp.toPx()).coerceAtMost(h)),
                strokeWidth = 1.5f.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            )

            // Linha Guia da Base Inferior (Horizontal tracejada sutil na descida de base)
            drawLine(
                color = Color(0x4482AAFF),
                start = Offset(0f, anchorY),
                end = Offset(w, anchorY),
                strokeWidth = 1.5f.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            )

            // 4. Traçado de Arraste da Origem até a Posição do Spin (Verde)
            val dragPath = Path().apply {
                moveTo(restX, restY)
                val midX = (restX + spinEdgeX) / 2f
                val midY = (restY + spinEdgeY) / 2f
                quadraticBezierTo(midX, midY, spinEdgeX, spinEdgeY)
            }
            drawPath(
                path = dragPath,
                color = Color(0xFF00E676),
                style = Stroke(
                    width = 3.5f.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                    cap = StrokeCap.Round
                )
            )

            // 5. Referência do Spin (Círculo de Giro com Faíscas)
            drawCircle(
                color = Color(0x28FFD54F),
                radius = spinRadius,
                center = Offset(anchorX, anchorY)
            )
            drawCircle(
                color = Color(0xFFFFD54F),
                radius = spinRadius,
                center = Offset(anchorX, anchorY),
                style = Stroke(
                    width = 2.5f.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                )
            )
            drawCircle(
                color = Color(0x77FFD54F),
                radius = spinRadius * 0.55f,
                center = Offset(anchorX, anchorY),
                style = Stroke(width = 1.5f.dp.toPx())
            )
            drawCircle(
                color = Color(0xFFFFD54F),
                radius = 4.dp.toPx(),
                center = Offset(anchorX, anchorY)
            )
            drawCircle(
                color = Color(0xFF00E676),
                radius = 5.dp.toPx(),
                center = Offset(spinEdgeX, spinEdgeY)
            )

            // 6. Traçado do Flick / Swipe de Lançamento (Até o ponto de soltura)
            val flickPath = Path().apply {
                moveTo(spinEdgeX, spinEdgeY)
                val ctrlX = (spinEdgeX + targetReleaseX) / 2f
                val ctrlY = (spinEdgeY + targetReleaseY) / 2f
                quadraticBezierTo(ctrlX, ctrlY, targetReleaseX, targetReleaseY)
            }
            drawPath(
                path = flickPath,
                color = Color(0xFF00E5FF),
                style = Stroke(
                    width = 4.5f.dp.toPx(),
                    cap = StrokeCap.Round
                )
            )

            // Seta na ponta do lançamento (direcionada para o ponto de soltura)
            val ctrlX = (spinEdgeX + targetReleaseX) / 2f
            val ctrlY = (spinEdgeY + targetReleaseY) / 2f
            val dirX = targetReleaseX - ctrlX
            val dirY = targetReleaseY - ctrlY
            val len = kotlin.math.sqrt(dirX * dirX + dirY * dirY)
            if (len > 0) {
                val unitX = dirX / len
                val unitY = dirY / len
                val arrowSize = 14.dp.toPx()
                val normalX = -unitY
                val normalY = unitX

                val arrowLeft = Offset(
                    targetReleaseX - unitX * arrowSize + normalX * (arrowSize * 0.5f),
                    targetReleaseY - unitY * arrowSize + normalY * (arrowSize * 0.5f)
                )
                val arrowRight = Offset(
                    targetReleaseX - unitX * arrowSize - normalX * (arrowSize * 0.5f),
                    targetReleaseY - unitY * arrowSize - normalY * (arrowSize * 0.5f)
                )
                val arrowPath = Path().apply {
                    moveTo(targetReleaseX, targetReleaseY)
                    lineTo(arrowLeft.x, arrowLeft.y)
                    lineTo(arrowRight.x, arrowRight.y)
                    close()
                }
                drawPath(path = arrowPath, color = Color(0xFF00E5FF))
            }

            // 7. Marcador da Origem da Pokébola (Repouso Inicial)
            drawCircle(
                color = Color(0x44E53935),
                radius = 20.dp.toPx(),
                center = Offset(restX, restY)
            )
            drawCircle(
                color = Color(0xFFE53935),
                radius = 14.dp.toPx(),
                center = Offset(restX, restY),
                style = Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                color = Color.White,
                radius = 5.dp.toPx(),
                center = Offset(restX, restY)
            )

            // 8. Marcador do Ponto de Soltura (Ponto Final do Gesto na Tela)
            drawCircle(
                color = Color(0x5500E5FF),
                radius = 22.dp.toPx(),
                center = Offset(targetReleaseX, targetReleaseY)
            )
            drawCircle(
                color = Color(0xFF00E5FF),
                radius = 12.dp.toPx(),
                center = Offset(targetReleaseX, targetReleaseY),
                style = Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                color = Color.White,
                radius = 4.dp.toPx(),
                center = Offset(targetReleaseX, targetReleaseY)
            )

            // 9. Rótulos Textuais Explicativos
            drawContext.canvas.nativeCanvas.drawText(
                "⚪ 1. Origem Pokébola",
                restX - 55.dp.toPx(),
                (restY + 28.dp.toPx()).coerceAtMost(h - 12.dp.toPx()),
                detailPaint
            )

            drawContext.canvas.nativeCanvas.drawText(
                "🌀 2. Spin (Giro)",
                (anchorX - spinRadius).coerceAtLeast(10.dp.toPx()),
                (anchorY + spinRadius + 20.dp.toPx()).coerceAtMost(h - 12.dp.toPx()),
                detailPaint
            )

            val textOnLeft = targetReleaseX > w * 0.62f
            val releaseTextX = if (textOnLeft) targetReleaseX - 170.dp.toPx() else targetReleaseX + 16.dp.toPx()
            val launchAngleDeg = (kotlin.math.atan2((startY - releaseY) * 2f, releaseXOffset) * 180.0 / Math.PI).toInt()

            drawContext.canvas.nativeCanvas.drawText(
                "🖐️ 3. Soltura",
                releaseTextX,
                targetReleaseY - 4.dp.toPx(),
                labelPaint
            )
            drawContext.canvas.nativeCanvas.drawText(
                "Ângulo: +${"%.2f".format(releaseXOffset)} (~${launchAngleDeg}°)",
                releaseTextX,
                targetReleaseY + 18.dp.toPx(),
                highlightCyanPaint
            )
        }

        // Etapa 1: Janela Central Padrão de Seleção (se nenhum parâmetro estiver selecionado)
        if (activeParam == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x44000000))
                    .clickable { onClose() },
                contentAlignment = Alignment.Center
            ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                colors = CardDefaults.cardColors(containerColor = Color(0xF4161626)),
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🎛️ Configuração de Lançamento",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0x33FFFFFF))
                                .clickable(onClick = onClose),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "✕", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Selecione a variável que deseja calibrar:",
                        color = Color(0xFFB0BEC5),
                        fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.Start)
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    // 5 Itens de Seleção
                    CalibrationMenuItem(
                        title = "↗️ Ângulo de Abertura (X)",
                        subtitle = "Soltura: ${((0.50f + releaseXOffset) * 100).toInt()}% • Offset +${"%.2f".format(releaseXOffset)}",
                        onClick = { activeParam = CalibrationParam.ANGLE }
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    CalibrationMenuItem(
                        title = "↕️ Altura / Alcance (Y)",
                        subtitle = "Soltura: ${(releaseY * 100).toInt()}% • ${when {
                            releaseY < 0.20f -> "Dynamax (Topo)"
                            releaseY < 0.32f -> "Longe / Alto"
                            releaseY < 0.45f -> "Médio"
                            else -> "Perto"
                        }}",
                        onClick = { activeParam = CalibrationParam.HEIGHT }
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    CalibrationMenuItem(
                        title = "⚡ Velocidade do Lançamento",
                        subtitle = "${swipeDuration}ms • ${when {
                            swipeDuration < 85 -> "Máxima Força"
                            swipeDuration < 105 -> "Rápido"
                            swipeDuration < 125 -> "Médio"
                            else -> "Suave"
                        }}",
                        onClick = { activeParam = CalibrationParam.SPEED }
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    CalibrationMenuItem(
                        title = "⬅️ Arrasto para Esquerda (X)",
                        subtitle = "Giro inicia em ${(startX * 100).toInt()}% da tela",
                        onClick = { activeParam = CalibrationParam.DRAG_LEFT }
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    CalibrationMenuItem(
                        title = "⬇️ Descida na Base (Y)",
                        subtitle = "Base em ${(startY * 100).toInt()}% da tela",
                        onClick = { activeParam = CalibrationParam.BASE_DESCENT }
                    )
                }
            }
        }
    } else {
        // Etapa 2: Janela Flutuante Móvel com o Slider Vertical Único Selecionado (Tela 100% Desobstruída)
        val param = activeParam!!
        Card(
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .width(160.dp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            offsetX += dragAmount.x
                            offsetY += dragAmount.y
                        }
                    },
                colors = CardDefaults.cardColors(containerColor = Color(0xF4161626)),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Header do Card Móvel
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = "⋮⋮", color = Color(0xFFB0BEC5), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = param.icon, fontSize = 13.sp)
                        }
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(0x33FFFFFF))
                                .clickable { activeParam = null },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "✕", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Slider Vertical Único conforme o parâmetro
                    when (param) {
                        CalibrationParam.ANGLE -> {
                            val launchAngleDeg = (kotlin.math.atan2((startY - releaseY) * 2f, releaseXOffset) * 180.0 / Math.PI).toInt()
                            Text(text = "Ângulo (X)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(text = "${((0.50f + releaseXOffset) * 100).toInt()}% (~${launchAngleDeg}°)", color = Color(0xFF00E5FF), fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                            val angleProgress = ((releaseXOffset - 0.05f) / 0.40f).coerceIn(0f, 1f)
                            VerticalCalibrationSlider(
                                progress = angleProgress,
                                onProgressChange = { releaseXOffset = 0.05f + it * 0.40f },
                                activeColor = Color(0xFF00E5FF)
                            )
                        }
                        CalibrationParam.HEIGHT -> {
                            val distanceLabel = when {
                                releaseY < 0.20f -> "Dynamax (Topo)"
                                releaseY < 0.32f -> "Longe / Alto"
                                releaseY < 0.45f -> "Médio"
                                else -> "Perto"
                            }
                            Text(text = "Altura (Y)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(text = "${(releaseY * 100).toInt()}% • $distanceLabel", color = Color(0xFF7C4DFF), fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                            val heightProgress = ((0.65f - releaseY) / 0.53f).coerceIn(0f, 1f)
                            VerticalCalibrationSlider(
                                progress = heightProgress,
                                onProgressChange = { releaseY = 0.65f - it * 0.53f },
                                activeColor = Color(0xFF7C4DFF)
                            )
                        }
                        CalibrationParam.SPEED -> {
                            val speedLabel = when {
                                swipeDuration < 85 -> "Máxima Força"
                                swipeDuration < 105 -> "Rápido"
                                swipeDuration < 125 -> "Médio"
                                else -> "Suave"
                            }
                            Text(text = "Velocidade", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(text = "${swipeDuration}ms • $speedLabel", color = Color(0xFFFFD54F), fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                            val speedProgress = ((150L - swipeDuration).toFloat() / 80f).coerceIn(0f, 1f)
                            VerticalCalibrationSlider(
                                progress = speedProgress,
                                onProgressChange = { swipeDuration = 150L - (it * 80f).toLong() },
                                activeColor = Color(0xFFFFD54F)
                            )
                        }
                        CalibrationParam.DRAG_LEFT -> {
                            Text(text = "Arrasto Esq (X)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(text = "${(startX * 100).toInt()}% da tela", color = Color(0xFF00E676), fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                            // Subir o dedo puxa mais para a esquerda (0.50f -> 0.15f)
                            val dragProgress = ((0.50f - startX) / 0.35f).coerceIn(0f, 1f)
                            VerticalCalibrationSlider(
                                progress = dragProgress,
                                onProgressChange = { startX = 0.50f - it * 0.35f },
                                activeColor = Color(0xFF00E676)
                            )
                        }
                        CalibrationParam.BASE_DESCENT -> {
                            Text(text = "Descida Base (Y)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(text = "${(startY * 100).toInt()}% da tela", color = Color(0xFF82AAFF), fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                            // Subir o dedo desce mais na base (0.82f -> 0.96f)
                            val descentProgress = ((startY - 0.82f) / 0.14f).coerceIn(0f, 1f)
                            VerticalCalibrationSlider(
                                progress = descentProgress,
                                onProgressChange = { startY = 0.82f + it * 0.14f },
                                activeColor = Color(0xFF82AAFF)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // APENAS O BOTÃO SALVAR (Sem botão de testar)
                    Button(
                        onClick = { onSaveParams(releaseY, releaseXOffset, swipeDuration, startY, startX) },
                        modifier = Modifier.fillMaxWidth().height(38.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(text = "💾 SALVAR", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
                    }
                }
            }
        }
    }
}

