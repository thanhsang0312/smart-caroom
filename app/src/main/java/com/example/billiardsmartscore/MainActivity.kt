package com.example.billiardsmartscore

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.billiardsmartscore.ui.theme.BilliardSmartScoreTheme

enum class ShotType { A_BANG, CHAM_BI }

data class BilliardBall(
    var position: Offset, // Normalized 0..1 relative to the cloth area
    val color: Color,
    val label: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { BilliardSmartScoreTheme { BilliardApp() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BilliardApp() {
    val context = LocalContext.current
    var isMockMode by remember { mutableStateOf(true) }
    var shotType by remember { mutableStateOf(ShotType.A_BANG) }
    var hasCameraPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { hasCameraPermission = it }
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Billiard AI - Diamond 50") },
                actions = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("A Băng", style = MaterialTheme.typography.labelSmall)
                        Switch(checked = shotType == ShotType.CHAM_BI, onCheckedChange = { shotType = if(it) ShotType.CHAM_BI else ShotType.A_BANG })
                        Text("Chạm Bi", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(end = 8.dp))
                        IconButton(onClick = { if (hasCameraPermission || isMockMode) isMockMode = !isMockMode else launcher.launch(Manifest.permission.CAMERA) }) {
                            Icon(if(isMockMode) Icons.Default.AdsClick else Icons.Default.Cameraswitch, "Toggle")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            if (isMockMode) BilliardMockView(shotType) else Text("Camera Mode Placeholder")
        }
    }
}

@Composable
fun BilliardMockView(shotType: ShotType) {
    var tableCorners by remember { mutableStateOf(listOf<Offset>()) }
    var cuePos by remember { mutableStateOf(Offset(0.2f, 0.8f)) } 
    var yellowPos by remember { mutableStateOf(Offset(0.7f, 0.2f)) }
    var redPos by remember { mutableStateOf(Offset(0.8f, 0.4f)) }
    
    val balls = listOf(
        BilliardBall(cuePos, Color.White, "CUE"),
        BilliardBall(yellowPos, Color.Yellow, "OBJ1"),
        BilliardBall(redPos, Color.Red, "OBJ2")
    )

    Box(modifier = Modifier.fillMaxSize()) {
        SyntheticBilliardTable(modifier = Modifier.fillMaxSize().padding(32.dp))
        BilliardOverlay(
            tableCorners = tableCorners,
            detectedBalls = balls,
            shotType = shotType,
            onPointsChange = { tableCorners = it },
            onBallMove = { idx, pos ->
                when(idx) {
                    0 -> cuePos = pos
                    1 -> yellowPos = pos
                    2 -> redPos = pos
                }
            }
        )
    }
}

@Composable
fun SyntheticBilliardTable(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val padding = 40f
        val tableSize = Size(w - padding * 2, h - padding * 2)

        drawRect(color = Color(0xFF4E342E), size = size) // Wood frame
        drawRect(color = Color(0xFF1B5E20), topLeft = Offset(padding, padding), size = tableSize) // Cloth

        val paint = android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 24f
            textAlign = android.graphics.Paint.Align.CENTER
        }

        // Diamonds for 2:1 ratio (8x4 sections)
        for (i in 0..8) {
            val x = padding + (tableSize.width / 8) * i
            drawCircle(Color.White.copy(0.7f), 6f, Offset(x, padding / 2))
            drawCircle(Color.White.copy(0.7f), 6f, Offset(x, h - padding / 2))
            
            // Labels for System 50
            val cueVal = 50 - (i * 5) // Bottom: 50, 45, 40... 10
            if (cueVal >= 10) drawContext.canvas.nativeCanvas.drawText("$cueVal", x, h - 10f, paint)
            
            val aimVal = i * 10 // Top: 0, 10, 20... 80
            if (aimVal <= 80) drawContext.canvas.nativeCanvas.drawText("$aimVal", x, 28f, paint)
        }
        for (i in 1..3) {
            val y = padding + (tableSize.height / 4) * i
            drawCircle(Color.White.copy(0.7f), 6f, Offset(padding / 2, y))
            drawCircle(Color.White.copy(0.7f), 6f, Offset(w - padding / 2, y))
        }
    }
}

@Composable
fun BilliardOverlay(
    tableCorners: List<Offset>,
    detectedBalls: List<BilliardBall>,
    shotType: ShotType,
    onPointsChange: (List<Offset>) -> Unit,
    onBallMove: (Int, Offset) -> Unit
) {
    var showDashboard by remember { mutableStateOf(true) }
    var dragIdx by remember { mutableIntStateOf(-1) }
    val density = LocalDensity.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val clothPadding = with(density) { 32.dp.toPx() } + 40f
        val cW = w - clothPadding * 2
        val cH = h - clothPadding * 2

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(tableCorners) {
                    detectTapGestures { offset ->
                        if (tableCorners.size < 4) onPointsChange(tableCorners + offset)
                        else onPointsChange(listOf(offset))
                    }
                }
                .pointerInput(detectedBalls) {
                    detectDragGestures(
                        onDragStart = { pos ->
                            dragIdx = detectedBalls.indexOfFirst {
                                val bPos = Offset(clothPadding + it.position.x * cW, clothPadding + it.position.y * cH)
                                (pos - bPos).getDistance() < 80f
                            }
                        },
                        onDrag = { change, _ ->
                            if (dragIdx != -1) {
                                val nX = ((change.position.x - clothPadding) / cW).coerceIn(0f, 1f)
                                val nY = ((change.position.y - clothPadding) / cH).coerceIn(0f, 1f)
                                onBallMove(dragIdx, Offset(nX, nY))
                            }
                        },
                        onDragEnd = { dragIdx = -1 }
                    )
                }
        ) {
            tableCorners.forEach { drawCircle(Color.Red, 12f, it) }

            if (tableCorners.size == 4) {
                val cue = detectedBalls[0]
                val red = detectedBalls[2]
                val cueScreenPos = Offset(clothPadding + cue.position.x * cW, clothPadding + cue.position.y * cH)
                val redScreenPos = Offset(clothPadding + red.position.x * cW, clothPadding + red.position.y * cH)

                // Logic Bộ số 50 chuẩn (Diamond System)
                // Bottom rail: Corner Left = 50, Right = 10. (8 diamonds)
                val cueVal = 50f - (cue.position.x * 40f) 
                
                // Arrival (3rd rail - Bottom): Where we want the ball to hit to reach Red
                val arrivalVal = 20f + (red.position.x * 20f) 
                
                // Formula: Cue - Arrival = Aim (Point on top rail)
                val aimVal = (cueVal - arrivalVal).coerceIn(0f, 80f)
                
                // Convert Aim value to Screen X (Top rail: 0 at left, 80 at right)
                val aimXNorm = aimVal / 80f
                val aimPos = Offset(clothPadding + aimXNorm * cW, clothPadding)

                val pathEffect = PathEffect.dashPathEffect(floatArrayOf(25f, 15f), 0f)

                if (shotType == ShotType.A_BANG) {
                    // 1. Bi chủ tới Băng 1 (Top)
                    drawLine(Color.White, cueScreenPos, aimPos, 5f, pathEffect = pathEffect)
                    
                    // 2. Băng 1 tới Băng 2 (Góc ngắn phải)
                    // Đây là phần "kì" lúc trước - giờ sẽ tính theo tuyến đường bida thực tế
                    val rail2X = w - clothPadding
                    // Tuyến đường bida 3 băng: Càng gần góc dậu, góc ra càng gắt
                    val rail2Y = clothPadding + (aimXNorm * cH * 1.2f).coerceIn(0f, cH)
                    val rail2Pos = Offset(rail2X, rail2Y)
                    drawLine(Color.White.copy(0.7f), aimPos, rail2Pos, 4f, pathEffect = pathEffect)
                    
                    // 3. Băng 2 tới Băng 3 (Bottom - Điểm Arrival)
                    val rail3Pos = Offset(clothPadding + (arrivalVal / 50f) * cW, h - clothPadding)
                    drawLine(Color.White.copy(0.7f), rail2Pos, rail3Pos, 4f, pathEffect = pathEffect)
                    
                    // 4. Băng 3 tới Bi mục tiêu
                    drawLine(Color(0xFFFFEB3B), rail3Pos, redScreenPos, 6f, pathEffect = pathEffect)
                }
            }

            // Vẽ Bi (Có đổ bóng nhẹ cho thật)
            detectedBalls.forEach { ball ->
                val pos = Offset(clothPadding + ball.position.x * cW, clothPadding + ball.position.y * cH)
                drawCircle(Color.Black.copy(0.3f), 28f, pos + Offset(4f, 4f)) // Shadow
                drawCircle(ball.color, 25f, pos)
                drawCircle(Color.Black, 25f, pos, style = Stroke(2f))
                // Điểm tâm bi
                drawCircle(Color.Black.copy(0.5f), 3f, pos)
            }
        }

        // Control Panel
        IconButton(onClick = { showDashboard = !showDashboard }, modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)) {
            Icon(if (showDashboard) Icons.Default.VisibilityOff else Icons.Default.Visibility, "Toggle", tint = Color.White)
        }

        AnimatedVisibility(visible = showDashboard, modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 60.dp, end = 16.dp)) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.85f)),
                elevation = CardDefaults.cardElevation(8.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("DIAMOND SYSTEM 50", color = Color.Cyan, style = MaterialTheme.typography.titleMedium)
                    val cueV = (50f - (detectedBalls[0].position.x * 40f)).toInt()
                    val arrivalV = (20f + (detectedBalls[2].position.x * 20f)).toInt()
                    val aimV = cueV - arrivalV
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Bi chủ (Cue): $cueV", color = Color.White)
                    Text("Điểm trúng (Arrival): $arrivalV", color = Color.White)
                    Text("Điểm ngắm (Aim): $aimV", color = Color.Yellow, style = MaterialTheme.typography.headlineSmall)
                    
                    Text("Kéo bi để tính toán lại", style = MaterialTheme.typography.labelSmall, color = Color.Gray, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}
