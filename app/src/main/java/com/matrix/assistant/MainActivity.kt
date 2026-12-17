package com.matrix.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.matrix.core.api.plugin.GamePlugin
import com.matrix.core.runtime.overlay.OverlayWindowManager
import com.matrix.core.runtime.plugin.PluginRegistry
import com.matrix.core.runtime.service.MatrixAssistantService

class MainActivity : ComponentActivity() {

    private val pluginRegistry = PluginRegistry.getInstance()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Notificação atualizada
    }

    private val mediaProjectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            com.matrix.core.runtime.capture.ScreenCaptureManager.setProjectionToken(result.resultCode, result.data!!)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF12121A)
                ) {
                    AssistantDashboard(
                        context = this,
                        pluginRegistry = pluginRegistry,
                        onRequestOverlayPermission = { requestOverlayPermission() },
                        onRequestNotificationPermission = { requestNotificationPermission() },
                        onRequestScreenCapturePermission = { requestScreenCapturePermission() },
                        onStartAssistant = { pluginId ->
                            MatrixAssistantService.startService(this, pluginId)
                        },
                        onStopAssistant = {
                            MatrixAssistantService.stopService(this)
                        }
                    )
                }
            }
        }
    }

    private fun requestScreenCapturePermission() {
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as? android.media.projection.MediaProjectionManager
        manager?.createScreenCaptureIntent()?.let { intent ->
            mediaProjectionLauncher.launch(intent)
        }
    }

    private fun requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
fun AssistantDashboard(
    context: Context,
    pluginRegistry: PluginRegistry,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestScreenCapturePermission: () -> Unit,
    onStartAssistant: (pluginId: String) -> Unit,
    onStopAssistant: () -> Unit
) {
    var hasOverlayPermission by remember { mutableStateOf(OverlayWindowManager.canDrawOverlays(context)) }
    val plugins = remember { pluginRegistry.getAvailablePlugins() }
    var selectedPluginId by remember { mutableStateOf(plugins.firstOrNull()?.metadata?.id ?: "") }
    val activePlugin by pluginRegistry.activePlugin.collectAsState()

    // Atualiza permissão quando a tela volta a ser visualizada
    LaunchedEffect(Unit) {
        hasOverlayPermission = OverlayWindowManager.canDrawOverlays(context)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Cabeçalho Principal
        item {
            Column {
                Text(
                    text = "Assistente Matriz",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "Plataforma de Overlay & Telemetria para Jogos Android",
                    fontSize = 13.sp,
                    color = Color(0xFF90A4AE)
                )
            }
        }

        // Card de Diagnóstico de Permissões
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E2E)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "PERMISSÕES DO SISTEMA",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF82AAFF)
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // Overlay Permission Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Janela Sobreposta (Overlay)",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = if (hasOverlayPermission) "Concedida ✓" else "Necessária para exibir a janela flutuante",
                                color = if (hasOverlayPermission) Color(0xFF00E676) else Color(0xFFFF5252),
                                fontSize = 12.sp
                            )
                        }
                        if (!hasOverlayPermission) {
                            Button(
                                onClick = onRequestOverlayPermission,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C4DFF)),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Ativar", fontSize = 12.sp)
                            }
                        }
                    }

                    // Notificações (Android 13+)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val hasNotification = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED

                        Spacer(modifier = Modifier.height(10.dp))
                        Divider(color = Color(0x22FFFFFF))
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Notificação Persistente",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = if (hasNotification) "Concedida ✓" else "Necessária para o Foreground Service",
                                    color = if (hasNotification) Color(0xFF00E676) else Color(0xFFFFB74D),
                                    fontSize = 12.sp
                                )
                            }
                            if (!hasNotification) {
                                Button(
                                    onClick = onRequestNotificationPermission,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF536DFE)),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Permitir", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    // Acessibilidade (Gestos e Toques Automáticos)
                    val hasAccessibility = com.matrix.core.runtime.accessibility.GestureDispatcher.isAvailable()
                    Spacer(modifier = Modifier.height(10.dp))
                    Divider(color = Color(0x22FFFFFF))
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Serviço de Acessibilidade",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = if (hasAccessibility) "Ativo ✓" else "Necessário para automação e treino de gestos",
                                color = if (hasAccessibility) Color(0xFF00E676) else Color(0xFFFFB74D),
                                fontSize = 12.sp
                            )
                        }
                        if (!hasAccessibility) {
                            Button(
                                onClick = {
                                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9800)),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Ativar", fontSize = 12.sp)
                            }
                        }
                    }

                    // Visão de Tela / MediaProjection
                    val hasScreenCapture = com.matrix.core.runtime.capture.ScreenCaptureManager.hasPermission()
                    Spacer(modifier = Modifier.height(10.dp))
                    Divider(color = Color(0x22FFFFFF))
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Visão de Tela (MediaProjection)",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = if (hasScreenCapture) "Ativa ✓" else "Necessária para detectar Pokémons e ignorar Poképaradas",
                                color = if (hasScreenCapture) Color(0xFF00E676) else Color(0xFFFFB74D),
                                fontSize = 12.sp
                            )
                        }
                        if (!hasScreenCapture) {
                            Button(
                                onClick = onRequestScreenCapturePermission,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B0FF)),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Permitir", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // Seleção de Pacote / Plugin de Jogo
        item {
            Text(
                text = "PACOTES DE JOGOS DISPONÍVEIS (${plugins.size})",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF82AAFF)
            )
        }

        items(plugins) { plugin ->
            PluginSelectionCard(
                plugin = plugin,
                isSelected = selectedPluginId == plugin.metadata.id,
                isActive = activePlugin?.metadata?.id == plugin.metadata.id,
                onSelect = { selectedPluginId = plugin.metadata.id }
            )
        }

        // Botões de Ação do Serviço
        item {
            Spacer(modifier = Modifier.height(8.dp))
            val isRunning = activePlugin != null

            Button(
                onClick = {
                    if (isRunning) {
                        onStopAssistant()
                    } else {
                        onStartAssistant(selectedPluginId)
                    }
                },
                enabled = hasOverlayPermission && selectedPluginId.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRunning) Color(0xFFE53935) else Color(0xFF00C853)
                )
            ) {
                Text(
                    text = if (isRunning) "PARAR ASSISTENTE MATRIZ" else "INICIAR ASSISTENTE SOBREPOSTO",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun PluginSelectionCard(
    plugin: GamePlugin,
    isSelected: Boolean,
    isActive: Boolean,
    onSelect: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .then(
                if (isSelected) Modifier.border(2.dp, Color(0xFF7C4DFF), RoundedCornerShape(12.dp))
                else Modifier
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) Color(0xFF252538) else Color(0xFF1A1A26)
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(if (isActive) Color(0xFF00E676) else if (isSelected) Color(0xFF7C4DFF) else Color(0xFF546E7A))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = plugin.metadata.name,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "v${plugin.metadata.version}",
                        color = Color(0xFF90A4AE),
                        fontSize = 11.sp
                    )
                }
                Text(
                    text = "Pacote Alvo: ${plugin.metadata.targetPackageName}",
                    color = Color(0xFF82AAFF),
                    fontSize = 11.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = plugin.metadata.description,
                    color = Color(0xFFB0BEC5),
                    fontSize = 12.sp
                )
            }
        }
    }
}
