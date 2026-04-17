package com.example.billiardsmartscore

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.billiardsmartscore.ui.theme.BilliardSmartScoreTheme
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import java.util.concurrent.Executors

// Data class để chứa thông tin quả bi
data class BilliardBall(
    val position: Offset,
    val color: Color,
    val label: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BilliardSmartScoreTheme {
                BilliardApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BilliardApp() {
    val context = LocalContext.current
    var isMockMode by remember { mutableStateOf(true) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> hasCameraPermission = granted }
    )

    LaunchedEffect(isMockMode) {
        if (!isMockMode && !hasCameraPermission) {
            launcher.launch(Manifest.permission.CAMERA)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Billiard Smart Score - M3 (AI Suggest)") },
                actions = {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 8.dp)) {
                        Text("Mock", style = MaterialTheme.typography.labelMedium)
                        Switch(checked = isMockMode, onCheckedChange = { isMockMode = it })
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            if (isMockMode) {
                BilliardMockView()
            } else if (hasCameraPermission) {
                BilliardCameraPreview()
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) {
                        Text("Cấp quyền Camera")
                    }
                }
            }
        }
    }
}

@Composable
fun BilliardMockView() {
    var tableCorners by remember { mutableStateOf(listOf<Offset>()) }
    val detectedBalls = remember {
        listOf(
            BilliardBall(Offset(0.2f, 0.7f), Color.White, "Bi Trắng"), // Vị trí điểm đầu ~50
            BilliardBall(Offset(0.7f, 0.3f), Color.Yellow, "Bi Vàng"),
            BilliardBall(Offset(0.8f, 0.4f), Color.Red, "Bi Đỏ")
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        SyntheticBilliardTable(modifier = Modifier.fillMaxSize().padding(32.dp))
        BilliardOverlay(
            tableCorners = tableCorners, 
            detectedBalls = detectedBalls,
            onPointsChange = { tableCorners = it },
            isMock = true
        )
    }
}

@Composable
fun SyntheticBilliardTable(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRect(color = Color(0xFF5D4037), size = size)
        val padding = 40f
        val tableSize = androidx.compose.ui.geometry.Size(w - padding * 2, h - padding * 2)
        drawRect(color = Color(0xFF2E7D32), topLeft = Offset(padding, padding), size = tableSize)

        // Diamonds
        val diamondColor = Color.White.copy(alpha = 0.8f)
        for (i in 1..7) {
            drawCircle(diamondColor, 5f, Offset(padding + (tableSize.width / 8) * i, padding / 2))
            drawCircle(diamondColor, 5f, Offset(padding + (tableSize.width / 8) * i, h - padding / 2))
        }
        for (i in 1..3) {
            drawCircle(diamondColor, 5f, Offset(padding / 2, padding + (tableSize.height / 4) * i))
            drawCircle(diamondColor, 5f, Offset(w - padding / 2, padding + (tableSize.height / 4) * i))
        }

        // Balls
        drawCircle(Color.White, 20f, Offset(w * 0.2f, h * 0.7f))
        drawCircle(Color.Yellow, 20f, Offset(w * 0.7f, h * 0.3f))
        drawCircle(Color.Red, 20f, Offset(w * 0.8f, h * 0.4f))
    }
}

@Composable
fun BilliardOverlay(
    tableCorners: List<Offset>, 
    detectedBalls: List<BilliardBall>,
    onPointsChange: (List<Offset>) -> Unit,
    isMock: Boolean = false
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(tableCorners) {
                    detectTapGestures { offset ->
                        if (tableCorners.size < 4) onPointsChange(tableCorners + offset)
                        else onPointsChange(listOf(offset))
                    }
                }
        ) {
            val w = size.width
            val h = size.height

            // 1. Vẽ khung bàn
            tableCorners.forEach { drawCircle(Color.Red, 15f, it) }
            if (tableCorners.size == 4) {
                for (i in 0..3) {
                    drawLine(Color.Green, tableCorners[i], tableCorners[(i + 1) % 4], 3f)
                }

                // 2. LOGIC AI GỢI Ý ĐƯỜNG BI (Bộ số 50)
                // Giả định Bi Trắng là bi chủ
                val cueBall = detectedBalls.find { it.color == Color.White }
                if (cueBall != null) {
                    val cuePos = if (isMock) Offset(cueBall.position.x * w, cueBall.position.y * h) else cueBall.position
                    
                    // Tính toán các điểm trên băng theo bộ số 50
                    // Công thức: ĐIỂM ĐẦU (Cue) - ĐIỂM TRÚNG (Arrival) = ĐIỂM CHẠM (Aim)
                    
                    // Giả lập một cú đánh: Đầu 50, Trúng 20 -> Chạm 30
                    val cueValue = 50f
                    val arrivalValue = 20f
                    val aimValue = cueValue - arrivalValue // 30
                    
                    // Chuyển đổi giá trị bộ số sang tọa độ màn hình (đơn giản hóa cho Mock)
                    val aimPoint = Offset(w * 0.5f, 40f + 32.dp.toPx()) // Điểm chạm băng 1
                    val secondRail = Offset(w - 40f - 32.dp.toPx(), h * 0.5f) // Băng 2
                    val thirdRail = Offset(w * 0.6f, h - 40f - 32.dp.toPx()) // Băng 3 (Điểm trúng 20)

                    // Vẽ đường kẻ gợi ý từ AI
                    val pathEffect = PathEffect.dashPathEffect(floatArrayOf(20f, 10f), 0f)
                    
                    // Đường 1: Bi chủ tới băng 1
                    drawLine(Color.White.copy(0.7f), cuePos, aimPoint, 4f, pathEffect = pathEffect)
                    // Đường 2: Băng 1 sang băng 2
                    drawLine(Color.White.copy(0.7f), aimPoint, secondRail, 4f, pathEffect = pathEffect)
                    // Đường 3: Băng 2 sang băng 3
                    drawLine(Color.White.copy(0.7f), secondRail, thirdRail, 4f, pathEffect = pathEffect)
                    // Đường 4: Từ băng 3 tới khu vực bi mục tiêu
                    val targetArea = Offset(w * 0.75f, h * 0.35f)
                    drawLine(Color(0xFFFFEB3B).copy(0.8f), thirdRail, targetArea, 6f, pathEffect = pathEffect)
                }
            }

            // Vẽ vòng nhận diện bi
            detectedBalls.forEach { ball ->
                val pos = if (isMock) Offset(ball.position.x * size.width, ball.position.y * size.height) else ball.position
                drawCircle(color = ball.color, radius = 30f, center = pos, style = Stroke(width = 4f))
            }
        }

        // Bảng trạng thái AI
        Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Surface(
                color = Color.Black.copy(alpha = 0.8f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.align(Alignment.BottomEnd)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("AI SUGGESTION", color = Color.Cyan, style = MaterialTheme.typography.labelLarge)
                        Spacer(modifier = Modifier.width(8.dp))
                        if(tableCorners.size == 4) Icon(androidx.compose.material.icons.Icons.Default.CheckCircle, "", tint = Color.Green, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = if(tableCorners.size < 4) "Hãy chọn 4 góc bàn để kích hoạt AI" 
                               else "Gợi ý: Đánh bộ số 50. Đầu: 50 | Chạm: 30 | Trúng: 20",
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

// Thêm icon để hiển thị
@Composable
fun BilliardCameraPreview() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }
    var tableCorners by remember { mutableStateOf(listOf<Offset>()) }
    var detectedBalls by remember { mutableStateOf(listOf<BilliardBall>()) }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val executor = Executors.newSingleThreadExecutor()
                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                    val options = ObjectDetectorOptions.Builder()
                        .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
                        .enableMultipleObjects().build()
                    val objectDetector = ObjectDetection.getClient(options)
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()

                    @androidx.camera.core.ExperimentalGetImage
                    imageAnalysis.setAnalyzer(executor) { imageProxy ->
                        val mediaImage = imageProxy.image
                        if (mediaImage != null) {
                            val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                            objectDetector.process(image)
                                .addOnSuccessListener { objects ->
                                    detectedBalls = objects.map { obj ->
                                        val box = obj.boundingBox
                                        BilliardBall(Offset(box.centerX().toFloat(), box.centerY().toFloat()), Color.Cyan, "Vật thể")
                                    }
                                }
                                .addOnCompleteListener { imageProxy.close() }
                        } else { imageProxy.close() }
                    }
                    try {
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageAnalysis)
                    } catch (e: Exception) { Log.e("BilliardApp", "Binding failed", e) }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )
        BilliardOverlay(tableCorners = tableCorners, detectedBalls = detectedBalls, onPointsChange = { tableCorners = it })
    }
}
