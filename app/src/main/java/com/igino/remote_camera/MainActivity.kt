package com.igino.remote_camera

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ExifInterface
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.InputType
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import com.google.android.material.bottomsheet.BottomSheetDialog
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.ExperimentalLensFacing
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.widget.ScrollView
import java.nio.ByteBuffer
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var localIpTextView: TextView
    private lateinit var remoteIpTextView: TextView
    private lateinit var statusTextView: TextView
    private lateinit var roleLabel: TextView
    private lateinit var becomeMasterButton: Button
    private lateinit var scanButton: ImageButton
    private lateinit var editPhotoButton: ImageButton
    private lateinit var loadPhotoButton: ImageButton
    private lateinit var captureButton: ImageButton
    private lateinit var switchCameraButton: ImageButton
    private lateinit var settingsButton: ImageButton
    private lateinit var closeButton: ImageButton
    private lateinit var cameraContainer: FrameLayout
    private lateinit var remoteImageView: ImageView
    private lateinit var localPreviewView: PreviewView
    private lateinit var bottomActionsBar: LinearLayout

    private lateinit var focusControlLayout: View
    private lateinit var autofocusSwitch: SwitchCompat
    private lateinit var focusSeekBar: SeekBar
    private lateinit var resolutionSeekBar: SeekBar
    private lateinit var resolutionLabelTextView: TextView
    private lateinit var zoomSeekBar: SeekBar
    private lateinit var zoomLabelTextView: TextView
    private var currentResolutionLevel = 1

    private lateinit var fullScreenDrawingContainer: View
    private lateinit var drawingView: DrawingView
    private lateinit var drawingColorIndicator: View
    private lateinit var clearDrawingButton: Button
    private lateinit var saveDrawingButton: Button
    private lateinit var closeDrawingButton: ImageButton

    private lateinit var slavePaletteContainer: View
    private lateinit var colorPaletteLayout: LinearLayout
    private lateinit var closePaletteButton: Button
    private lateinit var backToDrawingButton: Button
    private lateinit var brushSizeSeekBar: SeekBar
    private lateinit var brushSizeValueTextView: TextView
    private lateinit var brushSizePreviewView: View

    private lateinit var customShadePreview: View
    private lateinit var customShadeNameTextView: TextView
    private lateinit var customShadeHexTextView: TextView
    private lateinit var applyCustomShadeButton: Button
    private lateinit var hueSliderView: ColorSliderView
    private lateinit var shadeSliderView: ColorSliderView
    private lateinit var saturationSliderView: ColorSliderView
    private lateinit var generatedShadesContainer: LinearLayout
    private lateinit var colorHarmoniesContainer: LinearLayout
    private lateinit var imageEditingShadesContainer: LinearLayout

    private lateinit var paletteBadgeTextView: TextView
    private lateinit var paletteBadgeDescTextView: TextView
    private lateinit var paletteTabsLayout: LinearLayout
    private lateinit var tabPalette1Button: Button
    private lateinit var tabPalette2Button: Button
    private lateinit var tabPalette3Button: Button

    private lateinit var paletteToolsContainer: LinearLayout
    private lateinit var paletteColorsContainer: LinearLayout
    private lateinit var paletteShadesContainer: LinearLayout

    private var isEditingLocally = false
    private var isPendingLegoRecognition = false
    private var assignedPaletteIds: Set<Int> = setOf(1, 2, 3)

    private var currentHue: Float = 0f
    private var currentLightness: Float = 0.5f
    private var currentSaturation: Float = 1.0f
    private var currentCustomColor: Int = Color.RED

    private var isMaster = false
    private var isCameraBoxVisible = true
    @Volatile
    private var isStreamingRequested = true

    // Gestione multi-dispositivo (un solo master, molteplici slave)
    data class PeerConnection(
        val socket: Socket,
        val outputStream: DataOutputStream,
        val remoteIp: String,
        var role: String = "SLAVE",
        var deviceName: String = ""
    ) {
        @Volatile
        var isAlive: Boolean = true
    }

    private val connectedPeers = Collections.synchronizedMap(mutableMapOf<String, PeerConnection>())

    private val networkExecutor = Executors.newCachedThreadPool()
    private lateinit var cameraExecutor: ExecutorService
    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var activeImageCapture: ImageCapture? = null
    private var currentCameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

    private var nsdManager: NsdManager? = null
    private var serviceName: String = "RemoteCamera-${Build.MODEL.replace(" ", "_")}"
    private val serviceType = "_remotecamera._tcp"
    private val FIXED_PORT = 9000
    private var localPort: Int = -1
    private var serverSocket: ServerSocket? = null
    private var masterWebServerThread: Thread? = null
    private var masterServerSocket: ServerSocket? = null
    @Volatile private var isMasterWebServerRunning = false
    @Volatile private var lastWebPreviewBytes: ByteArray? = null
    private val masterCapturedPhotosList = Collections.synchronizedList(mutableListOf<ByteArray>())
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var isReconnecting = true

    private lateinit var prefs: SharedPreferences
    private val PREF_IS_MASTER = "is_master"
    private val PREF_KNOWN_IPS = "known_peer_ips"
    private val PREF_REBRICKABLE_API_KEY = "rebrickable_api_key"
    private val PREF_MQTT_SERVER = "mqtt_server"
    private val PREF_MQTT_USER = "mqtt_user"
    private val PREF_MQTT_PASSWORD = "mqtt_password"

    private var lastReceivedBitmap: Bitmap? = null
    private var lastCapturedPhoto: Bitmap? = null

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted && isMaster) {
            startCameraOnMaster()
        }
    }

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val bitmap = decodeBitmapFromUri(uri)
            if (bitmap != null) {
                lastCapturedPhoto = bitmap
                remoteImageView.setImageBitmap(bitmap)
                remoteImageView.visibility = View.VISIBLE
                editPhotoButton.visibility = View.VISIBLE
            }
        }
    }

    private fun decodeBitmapFromUri(uri: Uri): Bitmap? {
        return try {
            val inputStream = contentResolver.openInputStream(uri) ?: return null
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream.close()
            if (bitmap == null) return null

            val exifStream = contentResolver.openInputStream(uri)
            val exif = exifStream?.use { ExifInterface(it) }
            val orientation = exif?.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            ) ?: ExifInterface.ORIENTATION_NORMAL

            val rotationDegrees = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }

            if (rotationDegrees != 0) {
                val matrix = Matrix()
                matrix.postRotate(rotationDegrees.toFloat())
                val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                bitmap.recycle()
                rotated
            } else {
                bitmap
            }
        } catch (e: Exception) {
            Log.e("RemoteCamera", "Errore decodeBitmapFromUri: ${e.message}")
            null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            isReconnecting = true
            isClosingApp = false
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            enableEdgeToEdge()
            setContentView(R.layout.activity_main)

            prefs = getSharedPreferences("remote_camera_prefs", MODE_PRIVATE)

            ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
                val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
                insets
            }

            localIpTextView = findViewById(R.id.localIpTextView)
            remoteIpTextView = findViewById(R.id.remoteIpTextView)
            statusTextView = findViewById(R.id.statusTextView)
            roleLabel = findViewById(R.id.roleLabel)
            becomeMasterButton = findViewById(R.id.becomeMasterButton)
            scanButton = findViewById(R.id.scanButton)
            editPhotoButton = findViewById(R.id.editPhotoButton)
            loadPhotoButton = findViewById(R.id.loadPhotoButton)
            captureButton = findViewById(R.id.captureButton)
            switchCameraButton = findViewById(R.id.switchCameraButton)
            settingsButton = findViewById(R.id.settingsButton)
            closeButton = findViewById(R.id.closeButton)
            cameraContainer = findViewById(R.id.cameraContainer)
            remoteImageView = findViewById(R.id.remoteImageView)
            localPreviewView = findViewById(R.id.localPreviewView)
            bottomActionsBar = findViewById(R.id.bottomActionsBar)

            focusControlLayout = findViewById(R.id.focusControlLayout)
            autofocusSwitch = findViewById(R.id.autofocusSwitch)
            focusSeekBar = findViewById(R.id.focusSeekBar)
            resolutionSeekBar = findViewById(R.id.resolutionSeekBar)
            resolutionLabelTextView = findViewById(R.id.resolutionLabelTextView)
            zoomSeekBar = findViewById(R.id.zoomSeekBar)
            zoomLabelTextView = findViewById(R.id.zoomLabelTextView)

            resolutionSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    currentResolutionLevel = progress
                    val resText = when (progress) {
                        0 -> "Risoluzione: Bassa (HD)"
                        1 -> "Risoluzione: Media (Full HD)"
                        2 -> "Risoluzione: Alta (Massima)"
                        else -> "Risoluzione: Massima (RAW)"
                    }
                    resolutionLabelTextView.text = resText
                    if (fromUser) {
                        broadcastControlMessage("CMD_SET_RESOLUTION:$progress")
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })

            zoomSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val cam = camera
                    if (cam != null) {
                        val zoomState = cam.cameraInfo.zoomState.value
                        if (zoomState != null) {
                            val min = zoomState.minZoomRatio
                            val max = zoomState.maxZoomRatio
                            val ratio = min + (progress / 100f) * (max - min)
                            cam.cameraControl.setZoomRatio(ratio)
                            zoomLabelTextView.text = String.format(Locale.getDefault(), "Zoom: %.1fx", ratio)
                        }
                    }
                    if (fromUser) {
                        broadcastControlMessage("CMD_SET_ZOOM:$progress")
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })

            fullScreenDrawingContainer = findViewById(R.id.fullScreenDrawingContainer)
            drawingView = findViewById(R.id.drawingView)
            drawingColorIndicator = findViewById(R.id.drawingColorIndicator)
            clearDrawingButton = findViewById(R.id.clearDrawingButton)
            saveDrawingButton = findViewById(R.id.saveDrawingButton)
            closeDrawingButton = findViewById(R.id.closeDrawingButton)

            slavePaletteContainer = findViewById(R.id.slavePaletteContainer)
            colorPaletteLayout = findViewById(R.id.colorPaletteLayout)
            closePaletteButton = findViewById(R.id.closePaletteButton)
            backToDrawingButton = findViewById(R.id.backToDrawingButton)
            brushSizeSeekBar = findViewById(R.id.brushSizeSeekBar)
            brushSizeValueTextView = findViewById(R.id.brushSizeValueTextView)
            brushSizePreviewView = findViewById(R.id.brushSizePreviewView)

            customShadePreview = findViewById(R.id.customShadePreview)
            customShadeNameTextView = findViewById(R.id.customShadeNameTextView)
            customShadeHexTextView = findViewById(R.id.customShadeHexTextView)
            applyCustomShadeButton = findViewById(R.id.applyCustomShadeButton)
            hueSliderView = findViewById(R.id.hueSliderView)
            shadeSliderView = findViewById(R.id.shadeSliderView)
            saturationSliderView = findViewById(R.id.saturationSliderView)
            generatedShadesContainer = findViewById(R.id.generatedShadesContainer)
            colorHarmoniesContainer = findViewById(R.id.colorHarmoniesContainer)
            imageEditingShadesContainer = findViewById(R.id.imageEditingShadesContainer)

            brushSizeSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val size = progress.coerceAtLeast(2)
                    brushSizeValueTextView.text = "$size px"
                    updateBrushPreview(size)
                    drawingView.setStrokeWidth(size.toFloat())
                    if (fromUser) {
                        broadcastControlMessage("CMD_SET_DRAW_SIZE:$size")
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })

            paletteBadgeTextView = findViewById(R.id.paletteBadgeTextView)
            paletteBadgeDescTextView = findViewById(R.id.paletteBadgeDescTextView)
            paletteTabsLayout = findViewById(R.id.paletteTabsLayout)
            tabPalette1Button = findViewById(R.id.tabPalette1Button)
            tabPalette2Button = findViewById(R.id.tabPalette2Button)
            tabPalette3Button = findViewById(R.id.tabPalette3Button)

            paletteToolsContainer = findViewById(R.id.paletteToolsContainer)
            paletteColorsContainer = findViewById(R.id.paletteColorsContainer)
            paletteShadesContainer = findViewById(R.id.paletteShadesContainer)

            tabPalette1Button.setOnClickListener { onUserSelectedPaletteTab(1) }
            tabPalette2Button.setOnClickListener { onUserSelectedPaletteTab(2) }
            tabPalette3Button.setOnClickListener { onUserSelectedPaletteTab(3) }

            setupColorPalette()
            setupCustomShadePalette()

            applyPaletteVisibility(setOf(1, 2, 3))

            cameraExecutor = Executors.newSingleThreadExecutor()

            val localIp = getLocalIpAddress()
            localIpTextView.text = "Indirizzo Locale: $localIp"

            nsdManager = getSystemService(NSD_SERVICE) as? NsdManager

            // All'avvio tutti i dispositivi partono come Slave (non master)
            isMaster = false
            updateRoleUI()
            updateConnectionStatusUI()

            // Premendo "Diventa Master", attivo la mia fotocamera e la mostro agli slave
            becomeMasterButton.setOnClickListener {
                setMasterRole(true, broadcast = true)
            }

            switchCameraButton.setOnClickListener {
                if (isMaster) {
                    showCameraSelectionMenu()
                } else {
                    isCameraBoxVisible = !isCameraBoxVisible
                    updateCameraBoxUI()
                }
            }

            switchCameraButton.setOnLongClickListener {
                if (isMaster) {
                    showCameraSelectionMenu()
                } else {
                    sendControlMessageToMaster("CMD_GET_CAMERA_LIST")
                }
                true
            }

            autofocusSwitch.setOnCheckedChangeListener { _, isChecked ->
                focusSeekBar.visibility = if (isChecked) View.GONE else View.VISIBLE
                if (isChecked) {
                    sendControlMessageToMaster("CMD_AF_ON")
                } else {
                    sendControlMessageToMaster("CMD_AF_OFF")
                }
            }

            focusSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        sendControlMessageToMaster("CMD_FOCUS_SET:$progress")
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })

            scanButton.setOnClickListener {
                startManualScan()
            }

            settingsButton.setOnClickListener {
                showSettingsDialog()
            }

            editPhotoButton.setOnClickListener {
                if (lastCapturedPhoto != null) {
                    isEditingLocally = true
                    startDrawingMode()
                    distributePalettesToPeers()
                }
            }

            loadPhotoButton.setOnClickListener {
                pickImageLauncher.launch("image/*")
            }

            clearDrawingButton.setOnClickListener {
                drawingView.clearDrawing()
            }

            saveDrawingButton.setOnClickListener {
                val editedBitmap = drawingView.getCombinedBitmap()
                if (editedBitmap != null) {
                    thread {
                        saveImage(editedBitmap)
                    }
                }
            }

            closeDrawingButton.setOnClickListener {
                isEditingLocally = false
                stopDrawingMode()
                broadcastControlMessage("CMD_STOP_DRAWING")
            }

            closePaletteButton.setOnClickListener {
                if (fullScreenDrawingContainer.visibility == View.VISIBLE) {
                    slavePaletteContainer.visibility = View.GONE
                } else {
                    isEditingLocally = false
                    stopDrawingMode()
                    broadcastControlMessage("CMD_STOP_DRAWING")
                }
            }

            captureButton.setOnClickListener {
                showCaptureModeBottomSheet()
            }

            closeButton.setOnClickListener {
                cleanupAndExit(broadcast = true)
            }

            onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (slavePaletteContainer.visibility == View.VISIBLE && fullScreenDrawingContainer.visibility == View.VISIBLE) {
                        slavePaletteContainer.visibility = View.GONE
                    } else if (fullScreenDrawingContainer.visibility == View.VISIBLE || slavePaletteContainer.visibility == View.VISIBLE) {
                        isEditingLocally = false
                        stopDrawingMode()
                        broadcastControlMessage("CMD_STOP_DRAWING")
                    } else {
                        cleanupAndExit(broadcast = true)
                    }
                }
            })

            startServer()
            startAutoReconnectionLoop()

        } catch (e: Exception) {
            Log.e("RemoteCamera", "Crash in onCreate", e)
        }
    }

    private fun setMasterRole(newMaster: Boolean, broadcast: Boolean = true) {
        if (isMaster == newMaster) return
        isMaster = newMaster
        prefs.edit().putBoolean(PREF_IS_MASTER, isMaster).apply()

        runOnUiThread {
            updateRoleUI()
            updateConnectionStatusUI()
        }

        if (isMaster) {
            checkCameraPermission()
            startMasterWebServer()
            if (broadcast) {
                broadcastControlMessage("CMD_CLAIM_MASTER:${Build.MODEL.replace(":", "_")}")
            }
        } else {
            stopCamera()
            stopMasterWebServer()
            if (broadcast) {
                broadcastControlMessage("CMD_SET_ROLE:SLAVE")
            }
        }
    }

    private fun updateRoleUI() {
        stopDrawingMode()

        if (isMaster) {
            roleLabel.text = "Ruolo: MASTER (Fotocamera)"
            becomeMasterButton.visibility = View.GONE

            cameraContainer.visibility = View.VISIBLE
            remoteImageView.visibility = View.GONE
            localPreviewView.visibility = View.VISIBLE
            bottomActionsBar.visibility = View.VISIBLE
            captureButton.visibility = View.VISIBLE
            editPhotoButton.visibility = if (lastCapturedPhoto != null) View.VISIBLE else View.GONE
            loadPhotoButton.visibility = View.VISIBLE
            focusControlLayout.visibility = View.VISIBLE

            switchCameraButton.setColorFilter(Color.parseColor("#4CAF50"))
        } else {
            roleLabel.text = "Ruolo: SLAVE (Controllo)"
            becomeMasterButton.visibility = View.VISIBLE

            bottomActionsBar.visibility = View.VISIBLE
            scanButton.visibility = View.VISIBLE
            loadPhotoButton.visibility = View.VISIBLE
            editPhotoButton.visibility = if (lastCapturedPhoto != null) View.VISIBLE else View.GONE

            updateCameraBoxUI()
        }
    }

    private fun updateCameraBoxUI() {
        if (isMaster) {
            cameraContainer.visibility = View.VISIBLE
            localPreviewView.visibility = View.VISIBLE
            remoteImageView.visibility = View.GONE
            bottomActionsBar.visibility = View.VISIBLE
            captureButton.visibility = View.VISIBLE
            loadPhotoButton.visibility = View.VISIBLE
            focusControlLayout.visibility = View.VISIBLE
            return
        }

        bottomActionsBar.visibility = View.VISIBLE

        if (isCameraBoxVisible) {
            switchCameraButton.setColorFilter(Color.parseColor("#F44336"))
            cameraContainer.visibility = View.VISIBLE
            remoteImageView.visibility = View.VISIBLE
            localPreviewView.visibility = View.GONE
            captureButton.visibility = View.VISIBLE
            focusControlLayout.visibility = View.VISIBLE

            sendControlMessageToMaster("CMD_START_STREAM")
        } else {
            switchCameraButton.setColorFilter(Color.parseColor("#4CAF50"))
            cameraContainer.visibility = View.GONE
            remoteImageView.visibility = View.GONE
            captureButton.visibility = View.GONE
            focusControlLayout.visibility = View.GONE

            sendControlMessageToMaster("CMD_STOP_STREAM")
        }
    }

    private fun updateConnectionStatusUI() {
        val count = connectedPeers.size
        val webUrl = "http://${getLocalIpAddress()}:8080"
        if (count == 0) {
            remoteIpTextView.text = "Dispositivi connessi: 0"
            statusTextView.text = if (isMaster) {
                "MASTER: In attesa di slave | Web: $webUrl"
            } else {
                "Modalità: SLAVE (In attesa del Master)"
            }
        } else {
            val peerList = synchronized(connectedPeers) {
                connectedPeers.values.joinToString(", ") { peer ->
                    "${peer.deviceName.ifEmpty { peer.remoteIp }} (${peer.role})"
                }
            }
            remoteIpTextView.text = "Connessi ($count): $peerList"
            statusTextView.text = if (isMaster) {
                val slavesCount = synchronized(connectedPeers) { connectedPeers.values.count { it.role == "SLAVE" } }
                "MASTER: In streaming a $slavesCount Slave | Web: $webUrl"
            } else {
                val masterPeer = synchronized(connectedPeers) { connectedPeers.values.find { it.role == "MASTER" } }
                val masterName = masterPeer?.deviceName ?: masterPeer?.remoteIp ?: "In ricerca Master..."
                "SLAVE: Connesso a Master ($masterName)"
            }
        }
    }

    private fun updateBrushPreview(sizePx: Int) {
        val density = resources.displayMetrics.density
        val displaySize = (sizePx * density).toInt().coerceIn((6 * density).toInt(), (48 * density).toInt())
        val params = brushSizePreviewView.layoutParams
        params.width = displaySize
        params.height = displaySize
        brushSizePreviewView.layoutParams = params
    }

    private fun setupColorPalette() {
        colorPaletteLayout.removeAllViews()

        val colorList = listOf(
            Pair(Color.RED, "Rosso"),
            Pair(Color.GREEN, "Verde"),
            Pair(Color.BLUE, "Blu"),
            Pair(Color.YELLOW, "Giallo"),
            Pair(Color.MAGENTA, "Magenta"),
            Pair(Color.CYAN, "Ciano"),
            Pair(Color.parseColor("#FFA500"), "Arancione"),
            Pair(Color.parseColor("#800080"), "Viola"),
            Pair(Color.WHITE, "Bianco"),
            Pair(Color.BLACK, "Nero"),
            Pair(Color.parseColor("#FF1493"), "Rosa"),
            Pair(Color.parseColor("#8B4513"), "Marrone")
        )

        val density = resources.displayMetrics.density
        val columns = 3
        var currentRow: LinearLayout? = null

        colorList.forEachIndexed { index, (color, name) ->
            if (index % columns == 0) {
                currentRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        setMargins(0, (12 * density).toInt(), 0, (12 * density).toInt())
                    }
                }
                colorPaletteLayout.addView(currentRow)
            }

            val itemLayout = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )

                val circleView = View(this@MainActivity).apply {
                    val size = (60 * density).toInt()
                    layoutParams = LinearLayout.LayoutParams(size, size)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(color)
                        setStroke((3 * density).toInt(), Color.WHITE)
                    }
                }

                val textView = TextView(this@MainActivity).apply {
                    text = name
                    setTextColor(Color.WHITE)
                    textSize = 14f
                    gravity = Gravity.CENTER
                    setPadding(0, (6 * density).toInt(), 0, 0)
                }

                addView(circleView)
                addView(textView)

                setOnClickListener {
                    selectColorFromExternal(color)
                }
            }

            currentRow?.addView(itemLayout)
        }
    }

    private fun computeCurrentCustomColor(): Int {
        return ColorUtils.HSLToColor(floatArrayOf(currentHue, currentSaturation, currentLightness))
    }

    private fun applyPaletteVisibility(activeIds: Set<Int>) {
        assignedPaletteIds = activeIds
        runOnUiThread {
            paletteToolsContainer.visibility = if (activeIds.contains(1)) View.VISIBLE else View.GONE
            paletteColorsContainer.visibility = if (activeIds.contains(2)) View.VISIBLE else View.GONE
            paletteShadesContainer.visibility = if (activeIds.contains(3)) View.VISIBLE else View.GONE

            updatePaletteBadgeAndTabsUI()
        }
    }

    private fun updatePaletteBadgeAndTabsUI() {
        val density = resources.displayMetrics.density

        fun updateTabButton(button: Button, isSelected: Boolean) {
            button.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8 * density
                setColor(if (isSelected) Color.parseColor("#2196F3") else Color.parseColor("#333333"))
                if (isSelected) {
                    setStroke((2 * density).toInt(), Color.WHITE)
                }
            }
            button.setTextColor(if (isSelected) Color.WHITE else Color.parseColor("#AAAAAA"))
        }

        updateTabButton(tabPalette1Button, assignedPaletteIds.contains(1))
        updateTabButton(tabPalette2Button, assignedPaletteIds.contains(2))
        updateTabButton(tabPalette3Button, assignedPaletteIds.contains(3))

        when {
            assignedPaletteIds == setOf(1) -> {
                paletteBadgeTextView.text = "PALETTE 1: STRUMENTI (PENNELLO)"
                paletteBadgeDescTextView.text = "Dispositivo dedicato alla dimensione del pennello"
            }
            assignedPaletteIds == setOf(2) -> {
                paletteBadgeTextView.text = "PALETTE 2: COLORI BASE"
                paletteBadgeDescTextView.text = "Dispositivo dedicato ai 12 colori base"
            }
            assignedPaletteIds == setOf(3) -> {
                paletteBadgeTextView.text = "PALETTE 3: COLOR SCHEME & SFUMATURE"
                paletteBadgeDescTextView.text = "Dispositivo dedicato alle sfumature e armonie cromatiche"
            }
            assignedPaletteIds == setOf(2, 3) -> {
                paletteBadgeTextView.text = "PALETTE 2 & 3: COLORI E SFUMATURE"
                paletteBadgeDescTextView.text = "Dispositivo dedicato a colori, sfumature e armonie"
            }
            else -> {
                paletteBadgeTextView.text = "TUTTE LE PALETTE DISPONIBILI"
                paletteBadgeDescTextView.text = "Strumenti, colori e sfumature disponibili su questo dispositivo"
            }
        }
    }

    private fun parseAndApplyPaletteAssignment(config: String) {
        val ids = config.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toSet()
        val finalIds = if (ids.isEmpty()) setOf(1, 2, 3) else ids
        applyPaletteVisibility(finalIds)
    }

    private fun distributePalettesToPeers() {
        if (!isEditingLocally) return
        val peers = synchronized(connectedPeers) {
            connectedPeers.values.toList().sortedBy { it.remoteIp }
        }
        if (peers.isEmpty()) {
            applyPaletteVisibility(setOf(1, 2, 3))
            return
        }

        when (peers.size) {
            1 -> {
                sendDataToPeer(peers[0], 1, "CMD_START_DRAWING:1,2,3".toByteArray())
            }
            2 -> {
                sendDataToPeer(peers[0], 1, "CMD_START_DRAWING:1".toByteArray())
                sendDataToPeer(peers[1], 1, "CMD_START_DRAWING:2,3".toByteArray())
            }
            else -> {
                for (i in peers.indices) {
                    val assignedId = (i % 3) + 1
                    sendDataToPeer(peers[i], 1, "CMD_START_DRAWING:$assignedId".toByteArray())
                }
            }
        }
    }

    private fun onUserSelectedPaletteTab(paletteId: Int) {
        if (assignedPaletteIds == setOf(paletteId)) return
        val previousPaletteId = assignedPaletteIds.firstOrNull() ?: 1

        applyPaletteVisibility(setOf(paletteId))

        broadcastControlMessage("CMD_SWAP_PALETTE:$previousPaletteId:$paletteId")
    }

    private fun setupCustomShadePalette() {
        hueSliderView.setGradientColors(
            Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED
        )
        hueSliderView.progress = currentHue / 360f
        shadeSliderView.progress = currentLightness
        saturationSliderView.progress = currentSaturation

        updateShadeSlidersGradients()
        updateCustomShadePreviewUI()
        generateShadeSwatches()
        generateHarmonySwatches()

        hueSliderView.onProgressChanged = { progress, fromUser ->
            currentHue = (progress * 360f).coerceIn(0f, 360f)
            onCustomColorComponentsChanged(fromUser, isFinal = false)
        }
        hueSliderView.onTrackingStopped = {
            onCustomColorComponentsChanged(fromUser = true, isFinal = true)
        }

        shadeSliderView.onProgressChanged = { progress, fromUser ->
            currentLightness = progress.coerceIn(0f, 1f)
            onCustomColorComponentsChanged(fromUser, isFinal = false)
        }
        shadeSliderView.onTrackingStopped = {
            onCustomColorComponentsChanged(fromUser = true, isFinal = true)
        }

        saturationSliderView.onProgressChanged = { progress, fromUser ->
            currentSaturation = progress.coerceIn(0f, 1f)
            onCustomColorComponentsChanged(fromUser, isFinal = false)
        }
        saturationSliderView.onTrackingStopped = {
            onCustomColorComponentsChanged(fromUser = true, isFinal = true)
        }

        applyCustomShadeButton.setOnClickListener {
            applyColorToDrawing(currentCustomColor, broadcast = true)
        }

        customShadePreview.setOnClickListener {
            applyColorToDrawing(currentCustomColor, broadcast = true)
        }
    }

    private fun onCustomColorComponentsChanged(fromUser: Boolean, isFinal: Boolean) {
        currentCustomColor = computeCurrentCustomColor()
        updateShadeSlidersGradients()
        updateCustomShadePreviewUI()

        if (isFinal) {
            generateShadeSwatches()
            generateHarmonySwatches()
            populateImageEditingShades()
        }

        if (fromUser) {
            applyColorToDrawing(currentCustomColor, broadcast = isFinal)
        }
    }

    private fun updateShadeSlidersGradients() {
        val black = ColorUtils.HSLToColor(floatArrayOf(currentHue, currentSaturation, 0f))
        val mid = ColorUtils.HSLToColor(floatArrayOf(currentHue, currentSaturation, 0.5f))
        val white = ColorUtils.HSLToColor(floatArrayOf(currentHue, currentSaturation, 1f))
        shadeSliderView.setGradientColors(black, mid, white)

        val desat = ColorUtils.HSLToColor(floatArrayOf(currentHue, 0f, currentLightness))
        val sat = ColorUtils.HSLToColor(floatArrayOf(currentHue, 1f, currentLightness))
        saturationSliderView.setGradientColors(desat, sat)
    }

    private fun updateCustomShadePreviewUI() {
        val density = resources.displayMetrics.density
        customShadePreview.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(currentCustomColor)
            setStroke((2.5f * density).toInt(), Color.WHITE)
        }
        customShadeHexTextView.text = formatHexColor(currentCustomColor)
    }

    private fun formatHexColor(color: Int): String {
        return String.format("#%06X", 0xFFFFFF and color)
    }

    private fun applyColorToDrawing(color: Int, broadcast: Boolean = true) {
        currentCustomColor = color
        drawingView.setStrokeColor(color)
        drawingColorIndicator.setBackgroundColor(color)
        updateCustomShadePreviewUI()

        if (broadcast) {
            broadcastControlMessage("CMD_SET_DRAW_COLOR:$color")
        }
    }

    private fun selectColorFromExternal(color: Int) {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color, hsl)
        currentHue = hsl[0]
        currentSaturation = hsl[1]
        currentLightness = hsl[2]
        currentCustomColor = color

        hueSliderView.progress = currentHue / 360f
        shadeSliderView.progress = currentLightness
        saturationSliderView.progress = currentSaturation

        updateShadeSlidersGradients()
        updateCustomShadePreviewUI()
        generateShadeSwatches()
        generateHarmonySwatches()

        applyColorToDrawing(color, broadcast = true)
    }

    private fun syncColorFromRemote(color: Int) {
        currentCustomColor = color
        drawingView.setStrokeColor(color)
        drawingColorIndicator.setBackgroundColor(color)

        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color, hsl)
        currentHue = hsl[0]
        currentSaturation = hsl[1]
        currentLightness = hsl[2]

        hueSliderView.progress = currentHue / 360f
        shadeSliderView.progress = currentLightness
        saturationSliderView.progress = currentSaturation

        updateShadeSlidersGradients()
        updateCustomShadePreviewUI()
        generateShadeSwatches()
        generateHarmonySwatches()
    }

    private fun generateShadeSwatches() {
        generatedShadesContainer.removeAllViews()
        val density = resources.displayMetrics.density

        val lightnessLevels = listOf(
            0.12f to "Ombra",
            0.25f to "Scuro",
            0.38f to "Medio",
            0.50f to "Puro",
            0.65f to "Chiaro",
            0.78f to "Pastello",
            0.88f to "Chiarissimo",
            0.96f to "Luce"
        )

        for ((l, label) in lightnessLevels) {
            val shadeColor = ColorUtils.HSLToColor(floatArrayOf(currentHue, currentSaturation, l))

            val itemLayout = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding((6 * density).toInt(), (4 * density).toInt(), (6 * density).toInt(), (4 * density).toInt())

                val circleView = View(this@MainActivity).apply {
                    val size = (42 * density).toInt()
                    layoutParams = LinearLayout.LayoutParams(size, size)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(shadeColor)
                        setStroke((2 * density).toInt(), Color.parseColor("#888888"))
                    }
                }

                val textView = TextView(this@MainActivity).apply {
                    text = label
                    setTextColor(Color.parseColor("#CCCCCC"))
                    textSize = 10f
                    gravity = Gravity.CENTER
                    setPadding(0, (3 * density).toInt(), 0, 0)
                }

                addView(circleView)
                addView(textView)

                setOnClickListener {
                    currentLightness = l
                    shadeSliderView.progress = l
                    onCustomColorComponentsChanged(fromUser = true, isFinal = true)
                }
            }

            generatedShadesContainer.addView(itemLayout)
        }
    }

    private fun generateHarmonySwatches() {
        colorHarmoniesContainer.removeAllViews()
        val density = resources.displayMetrics.density

        val harmonies = listOf(
            "Base" to currentHue,
            "Complementare" to ((currentHue + 180f) % 360f),
            "Analogo +" to ((currentHue + 30f) % 360f),
            "Analogo -" to ((currentHue + 330f) % 360f),
            "Triadico 1" to ((currentHue + 120f) % 360f),
            "Triadico 2" to ((currentHue + 240f) % 360f)
        )

        for ((name, hue) in harmonies) {
            val harmonyColor = ColorUtils.HSLToColor(floatArrayOf(hue, currentSaturation, currentLightness))

            val itemLayout = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding((6 * density).toInt(), (4 * density).toInt(), (6 * density).toInt(), (4 * density).toInt())

                val circleView = View(this@MainActivity).apply {
                    val size = (42 * density).toInt()
                    layoutParams = LinearLayout.LayoutParams(size, size)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(harmonyColor)
                        setStroke((2 * density).toInt(), Color.parseColor("#888888"))
                    }
                }

                val textView = TextView(this@MainActivity).apply {
                    text = name
                    setTextColor(Color.parseColor("#CCCCCC"))
                    textSize = 10f
                    gravity = Gravity.CENTER
                    setPadding(0, (3 * density).toInt(), 0, 0)
                }

                addView(circleView)
                addView(textView)

                setOnClickListener {
                    currentHue = hue
                    hueSliderView.progress = currentHue / 360f
                    onCustomColorComponentsChanged(fromUser = true, isFinal = true)
                }
            }

            colorHarmoniesContainer.addView(itemLayout)
        }
    }

    private fun startDrawingMode() {
        val photo = lastCapturedPhoto ?: return
        runOnUiThread {
            fullScreenDrawingContainer.visibility = View.VISIBLE
            drawingView.setPhoto(photo)
            drawingView.setStrokeColor(currentCustomColor)
            drawingColorIndicator.setBackgroundColor(currentCustomColor)
            populateImageEditingShades()
        }
    }

    private fun populateImageEditingShades() {
        if (!::imageEditingShadesContainer.isInitialized) return
        imageEditingShadesContainer.removeAllViews()
        val density = resources.displayMetrics.density

        val colorItems = mutableListOf<Pair<String, Int>>()

        val lightnessLevels = listOf(
            0.12f to "Ombra",
            0.25f to "Scuro",
            0.38f to "Medio",
            0.50f to "Puro",
            0.65f to "Chiaro",
            0.78f to "Pastello",
            0.88f to "Chiarissimo",
            0.96f to "Luce"
        )
        for ((l, label) in lightnessLevels) {
            val shadeColor = ColorUtils.HSLToColor(floatArrayOf(currentHue, currentSaturation, l))
            colorItems.add(label to shadeColor)
        }

        val harmonies = listOf(
            "Base" to currentHue,
            "Comp" to ((currentHue + 180f) % 360f),
            "Ana+" to ((currentHue + 30f) % 360f),
            "Ana-" to ((currentHue + 330f) % 360f),
            "Tri1" to ((currentHue + 120f) % 360f),
            "Tri2" to ((currentHue + 240f) % 360f)
        )
        for ((name, hue) in harmonies) {
            val harmonyColor = ColorUtils.HSLToColor(floatArrayOf(hue, currentSaturation, currentLightness))
            colorItems.add(name to harmonyColor)
        }

        for ((label, color) in colorItems) {
            val itemLayout = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding((6 * density).toInt(), (4 * density).toInt(), (6 * density).toInt(), (4 * density).toInt())

                val circleView = View(this@MainActivity).apply {
                    val size = (38 * density).toInt()
                    layoutParams = LinearLayout.LayoutParams(size, size)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(color)
                        setStroke((2 * density).toInt(), Color.parseColor("#FFFFFF"))
                    }
                }

                val textView = TextView(this@MainActivity).apply {
                    text = label
                    setTextColor(Color.parseColor("#CCCCCC"))
                    textSize = 9f
                    gravity = Gravity.CENTER
                    setPadding(0, (2 * density).toInt(), 0, 0)
                }

                addView(circleView)
                addView(textView)

                setOnClickListener {
                    applyColorToDrawing(color, broadcast = true)
                }
            }

            imageEditingShadesContainer.addView(itemLayout)
        }
    }

    private fun showSettingsDialog() {
        val context = this
        val scrollView = ScrollView(context).apply {
            setPadding(48, 32, 48, 32)
        }
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val apiKeyInput = EditText(context).apply {
            hint = "Rebrickable API Key"
            setText(prefs.getString(PREF_REBRICKABLE_API_KEY, "") ?: "")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        }

        val mqttServerInput = EditText(context).apply {
            hint = "es. tcp://broker.hivemq.com:1883"
            setText(prefs.getString(PREF_MQTT_SERVER, "") ?: "")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }

        val mqttUserInput = EditText(context).apply {
            hint = "Username MQTT"
            setText(prefs.getString(PREF_MQTT_USER, "") ?: "")
            inputType = InputType.TYPE_CLASS_TEXT
        }

        val mqttPasswordInput = EditText(context).apply {
            hint = "Password MQTT"
            setText(prefs.getString(PREF_MQTT_PASSWORD, "") ?: "")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }

        layout.addView(TextView(context).apply { text = "Rebrickable API Key:"; setPadding(0, 8, 0, 4); setTextColor(Color.DKGRAY) })
        layout.addView(apiKeyInput)
        layout.addView(TextView(context).apply { text = "Indirizzo Server MQTT (Broker URL):"; setPadding(0, 24, 0, 4); setTextColor(Color.DKGRAY) })
        layout.addView(mqttServerInput)
        layout.addView(TextView(context).apply { text = "Username MQTT:"; setPadding(0, 24, 0, 4); setTextColor(Color.DKGRAY) })
        layout.addView(mqttUserInput)
        layout.addView(TextView(context).apply { text = "Password MQTT:"; setPadding(0, 24, 0, 4); setTextColor(Color.DKGRAY) })
        layout.addView(mqttPasswordInput)

        scrollView.addView(layout)

        AlertDialog.Builder(context)
            .setTitle("Impostazioni")
            .setView(scrollView)
            .setPositiveButton("Salva") { _, _ ->
                val apiKey = apiKeyInput.text.toString().trim()
                val mqttServer = mqttServerInput.text.toString().trim()
                val mqttUser = mqttUserInput.text.toString().trim()
                val mqttPassword = mqttPasswordInput.text.toString().trim()

                prefs.edit()
                    .putString(PREF_REBRICKABLE_API_KEY, apiKey)
                    .putString(PREF_MQTT_SERVER, mqttServer)
                    .putString(PREF_MQTT_USER, mqttUser)
                    .putString(PREF_MQTT_PASSWORD, mqttPassword)
                    .apply()
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun publishLegoToMqtt(partNum: String, partName: String, category: String, catId: String, year: String, confidence: String, imgUrl: String) {
        val serverUri = prefs.getString(PREF_MQTT_SERVER, "") ?: ""
        if (serverUri.isEmpty()) return

        val username = prefs.getString(PREF_MQTT_USER, "") ?: ""
        val password = prefs.getString(PREF_MQTT_PASSWORD, "") ?: ""

        thread {
            try {
                val clientId = "RemoteCamera_" + System.currentTimeMillis()
                val mqttClient = MqttClient(serverUri, clientId, null)
                val options = MqttConnectOptions().apply {
                    isCleanSession = true
                    if (username.isNotEmpty()) {
                        userName = username
                    }
                    if (password.isNotEmpty()) {
                        setPassword(password.toCharArray())
                    }
                    connectionTimeout = 5
                }

                mqttClient.connect(options)

                val json = JSONObject().apply {
                    put("part_num", partNum)
                    put("part_name", partName)
                    put("category", category)
                    put("category_id", catId)
                    put("year", year)
                    put("confidence", confidence)
                    put("image_url", imgUrl)
                    put("timestamp", System.currentTimeMillis())
                }

                val topic = "remote_camera/lego_found"
                val message = MqttMessage(json.toString().toByteArray(Charsets.UTF_8)).apply {
                    qos = 1
                }

                mqttClient.publish(topic, message)
                mqttClient.disconnect()
                mqttClient.close()
                Log.d("RemoteCamera", "Dati Lego pubblicati con successo su MQTT: $serverUri -> $topic")
            } catch (e: Exception) {
                Log.e("RemoteCamera", "Errore pubblicazione MQTT: ${e.message}", e)
            }
        }
    }

    private fun stopDrawingMode() {
        runOnUiThread {
            fullScreenDrawingContainer.visibility = View.GONE
            slavePaletteContainer.visibility = View.GONE
        }
    }

    private fun takePhotoAndRecognize(requesterPeer: PeerConnection?) {
        val capture = activeImageCapture ?: return
        capture.takePicture(cameraExecutor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                try {
                    val rawBmp = image.toBitmap()
                    val rotation = image.imageInfo.rotationDegrees
                    val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                    val rotatedBmp = Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true)
                    val scaledBmp = when (currentResolutionLevel) {
                        0 -> scaleBitmapMaxDimension(rotatedBmp, 1280)
                        1 -> scaleBitmapMaxDimension(rotatedBmp, 1920)
                        else -> rotatedBmp
                    }
                    performLegoRecognitionForPeer(requesterPeer, scaledBmp)
                    image.close()
                    rawBmp.recycle()
                    if (rotatedBmp !== rawBmp) rotatedBmp.recycle()
                } catch (e: Exception) {
                    Log.e("RemoteCamera", "Errore scatto per riconoscimento: ${e.message}")
                    if (requesterPeer != null) {
                        sendDataToPeer(requesterPeer, 1, "CMD_LEGO_ERROR::Errore scatto fotocamera Master".toByteArray())
                    }
                }
            }
            override fun onError(exception: ImageCaptureException) {
                Log.e("RemoteCamera", "Scatto fallito: ${exception.message}")
                if (requesterPeer != null) {
                    sendDataToPeer(requesterPeer, 1, "CMD_LEGO_ERROR::Scatto fotocamera fallito".toByteArray())
                }
            }
        })
    }

    private fun recognizeLegoPart() {
        val bitmap = lastCapturedPhoto
        if (bitmap == null) {
            if (isMaster) {
                val capture = activeImageCapture
                if (capture == null) {
                    return
                }
                capture.takePicture(cameraExecutor, object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        try {
                            val rawBmp = image.toBitmap()
                            val rotation = image.imageInfo.rotationDegrees
                            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                            val rotatedBmp = Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true)
                            val scaledBmp = when (currentResolutionLevel) {
                                0 -> scaleBitmapMaxDimension(rotatedBmp, 1280)
                                1 -> scaleBitmapMaxDimension(rotatedBmp, 1920)
                                else -> rotatedBmp
                            }
                            performLegoRecognitionForPeer(null, scaledBmp)
                            image.close()
                            rawBmp.recycle()
                            if (rotatedBmp !== rawBmp) rotatedBmp.recycle()
                        } catch (e: Exception) {
                            Log.e("RemoteCamera", "Errore scatto per riconoscimento: ${e.message}")
                        }
                    }
                    override fun onError(exception: ImageCaptureException) {}
                })
            } else {
                sendControlMessageToMaster("CMD_RECOGNISE_LEGO")
            }
            return
        }

        val scaledBmp = when (currentResolutionLevel) {
            0 -> scaleBitmapMaxDimension(bitmap, 1280)
            1 -> scaleBitmapMaxDimension(bitmap, 1920)
            else -> bitmap
        }
        performLegoRecognitionForPeer(null, scaledBmp)
    }

    private fun performLegoRecognitionForPeer(peer: PeerConnection?, bitmap: Bitmap) {
        thread {
            try {
                val stream = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream)
                val imageBytes = stream.toByteArray()

                val endpoints = listOf(
                    "https://api.brickognize.com/predict/",
                    "https://api.brickognize.com/v2/predict/",
                    "https://api.brickognize.com/v3/predict/"
                )

                var responseJsonStr: String? = null
                var successResponseCode = -1

                for (endpointUrl in endpoints) {
                    try {
                        val boundary = "Boundary_" + System.currentTimeMillis()
                        val url = URL(endpointUrl)
                        val connection = (url.openConnection() as HttpURLConnection).apply {
                            requestMethod = "POST"
                            doOutput = true
                            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                            setRequestProperty("Accept", "application/json")
                            connectTimeout = 10000
                            readTimeout = 10000
                        }

                        connection.outputStream.use { outputStream ->
                            val writer = PrintWriter(OutputStreamWriter(outputStream, "UTF-8"), true)
                            writer.append("--$boundary\r\n")
                            writer.append("Content-Disposition: form-data; name=\"query_image\"; filename=\"lego.jpg\"\r\n")
                            writer.append("Content-Type: image/jpeg\r\n\r\n")
                            writer.flush()

                            outputStream.write(imageBytes)
                            outputStream.flush()

                            writer.append("\r\n--$boundary--\r\n")
                            writer.flush()
                        }

                        successResponseCode = connection.responseCode
                        if (successResponseCode == HttpURLConnection.HTTP_OK) {
                            responseJsonStr = connection.inputStream.bufferedReader().use { it.readText() }
                            connection.disconnect()
                            break
                        } else {
                            connection.disconnect()
                        }
                    } catch (e: Exception) {
                        Log.d("RemoteCamera", "Tentativo endpoint $endpointUrl fallito: ${e.message}")
                    }
                }

                if (responseJsonStr == null || successResponseCode != HttpURLConnection.HTTP_OK) {
                    if (peer != null) {
                        sendDataToPeer(peer, 1, "CMD_LEGO_ERROR::Brickognize: Errore endpoint".toByteArray())
                    }
                    return@thread
                }

                val jsonRoot = JSONObject(responseJsonStr)
                val itemsArray = jsonRoot.optJSONArray("items")
                if (itemsArray == null || itemsArray.length() == 0) {
                    if (peer != null) {
                        sendDataToPeer(peer, 1, "CMD_LEGO_ERROR::Nessun mattoncino Lego riconosciuto".toByteArray())
                    }
                    return@thread
                }

                val bestItem = itemsArray.getJSONObject(0)
                val brickId = bestItem.optString("id", "")
                val brickName = bestItem.optString("name", "Sconosciuto")
                val score = bestItem.optDouble("score", 0.0)

                val externalIds = bestItem.optJSONObject("external_ids")
                val rebrickableIds = externalIds?.optJSONArray("rebrickable")
                val partNum = if (rebrickableIds != null && rebrickableIds.length() > 0) {
                    rebrickableIds.getString(0)
                } else {
                    brickId
                }

                var rebrickablePartName = brickName
                var rebrickableYear = ""
                var rebrickableCategory = ""
                var rebrickableCatId = ""
                var rebrickableImgUrl = ""

                if (partNum.isNotEmpty()) {
                    val apiKey = prefs.getString(PREF_REBRICKABLE_API_KEY, "") ?: ""
                    try {
                        val rebUrl = URL("https://rebrickable.com/api/v3/lego/parts/$partNum/")
                        val rebConn = (rebUrl.openConnection() as HttpURLConnection).apply {
                            requestMethod = "GET"
                            if (apiKey.isNotEmpty()) {
                                setRequestProperty("Authorization", "key $apiKey")
                            }
                            setRequestProperty("Accept", "application/json")
                            connectTimeout = 10000
                            readTimeout = 10000
                        }

                        if (rebConn.responseCode == HttpURLConnection.HTTP_OK) {
                            val rebJsonStr = rebConn.inputStream.bufferedReader().use { it.readText() }
                            val rebObj = JSONObject(rebJsonStr)
                            rebrickablePartName = rebObj.optString("name", brickName)
                            rebrickableYear = rebObj.optString("year_from", "")
                            rebrickableCatId = rebObj.optString("part_cat_id", "")
                            rebrickableImgUrl = rebObj.optString("part_img_url", "")

                            if (rebrickableCatId.isNotEmpty()) {
                                try {
                                    val catUrl = URL("https://rebrickable.com/api/v3/lego/part_categories/$rebrickableCatId/")
                                    val catConn = (catUrl.openConnection() as HttpURLConnection).apply {
                                        requestMethod = "GET"
                                        if (apiKey.isNotEmpty()) {
                                            setRequestProperty("Authorization", "key $apiKey")
                                        }
                                        setRequestProperty("Accept", "application/json")
                                        connectTimeout = 5000
                                        readTimeout = 5000
                                    }
                                    if (catConn.responseCode == HttpURLConnection.HTTP_OK) {
                                        val catJsonStr = catConn.inputStream.bufferedReader().use { it.readText() }
                                        val catObj = JSONObject(catJsonStr)
                                        rebrickableCategory = catObj.optString("name", "")
                                    }
                                    catConn.disconnect()
                                } catch (e: Exception) {
                                    Log.e("RemoteCamera", "Errore Rebrickable Category API: ${e.message}")
                                }
                            }
                        }
                        rebConn.disconnect()
                    } catch (e: Exception) {
                        Log.e("RemoteCamera", "Errore Rebrickable API: ${e.message}")
                    }
                }

                val confidencePercent = (score * 100).toInt()
                val safeName = rebrickablePartName.replace("::", "_")
                val safeCat = rebrickableCategory.replace("::", "_")
                val safeCatId = rebrickableCatId.replace("::", "_")
                val safeYear = rebrickableYear.replace("::", "_")

                publishLegoToMqtt(partNum, rebrickablePartName, rebrickableCategory, rebrickableCatId, rebrickableYear, confidencePercent.toString(), rebrickableImgUrl)

                if (peer != null) {
                    val resultMsg = "CMD_LEGO_RESULT::$partNum::$safeName::$safeCat::$safeCatId::$safeYear::$confidencePercent::$rebrickableImgUrl"
                    sendLegoResultToPeer(peer, imageBytes, resultMsg)
                } else {
                    showLegoResultDialog(bitmap, partNum, rebrickablePartName, rebrickableCategory, rebrickableCatId, rebrickableYear, confidencePercent.toString(), rebrickableImgUrl)
                }

            } catch (e: Exception) {
                Log.e("RemoteCamera", "Errore riconoscimento Lego: ${e.message}", e)
                if (peer != null) {
                    sendDataToPeer(peer, 1, "CMD_LEGO_ERROR::Errore di elaborazione".toByteArray())
                }
            }
        }
    }

    private fun showLegoResultDialog(capturedBitmap: Bitmap?, partNum: String, partName: String, category: String, catId: String, year: String, confidence: String, imgUrl: String) {
        thread {
            var dbBitmap: Bitmap? = null
            if (imgUrl.isNotEmpty()) {
                try {
                    val imgConn = URL(imgUrl).openConnection() as HttpURLConnection
                    imgConn.connectTimeout = 5000
                    imgConn.readTimeout = 5000
                    if (imgConn.responseCode == HttpURLConnection.HTTP_OK) {
                        dbBitmap = BitmapFactory.decodeStream(imgConn.inputStream)
                    }
                    imgConn.disconnect()
                } catch (e: Exception) {
                    Log.e("RemoteCamera", "Errore download immagine Rebrickable: ${e.message}")
                }
            }

            val resultMessage = buildString {
                append("Nome: $partName\n")
                append("Codice Parte: $partNum\n")
                if (category.isNotEmpty()) append("Categoria: $category\n")
                if (catId.isNotEmpty()) append("ID Categoria (part_cat_id): $catId\n")
                if (year.isNotEmpty()) append("Anno: $year\n")
                append("Affidabilità: $confidence%")
            }

            runOnUiThread {
                val density = resources.displayMetrics.density
                val dialogLayout = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding((16 * density).toInt(), (16 * density).toInt(), (16 * density).toInt(), (16 * density).toInt())
                    gravity = Gravity.CENTER_HORIZONTAL
                    setBackgroundColor(Color.parseColor("#1E1E1E"))
                }

                val imagesLayout = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        (150 * density).toInt()
                    ).apply {
                        setMargins(0, 0, 0, (12 * density).toInt())
                    }
                }

                if (capturedBitmap != null) {
                    val capturedImageView = ImageView(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                            setMargins(4, 4, 4, 4)
                        }
                        setImageBitmap(capturedBitmap)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                    imagesLayout.addView(capturedImageView)
                }

                val dbImageView = ImageView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, if (capturedBitmap != null) 1f else 2f).apply {
                        setMargins(4, 4, 4, 4)
                    }
                    if (dbBitmap != null) {
                        setImageBitmap(dbBitmap)
                    } else {
                        setBackgroundColor(Color.parseColor("#333333"))
                    }
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }
                imagesLayout.addView(dbImageView)
                dialogLayout.addView(imagesLayout)

                val labelsLayout = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        setMargins(0, 0, 0, (12 * density).toInt())
                    }
                }

                if (capturedBitmap != null) {
                    val labelCaptured = TextView(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        text = "Foto Scattata"
                        gravity = Gravity.CENTER
                        textSize = 12f
                        setTextColor(Color.parseColor("#AAAAAA"))
                    }
                    labelsLayout.addView(labelCaptured)
                }

                val labelDb = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, if (capturedBitmap != null) 1f else 2f)
                    text = "Database Rebrickable"
                    gravity = Gravity.CENTER
                    textSize = 12f
                    setTextColor(Color.parseColor("#AAAAAA"))
                }
                labelsLayout.addView(labelDb)
                dialogLayout.addView(labelsLayout)

                val detailsTextView = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        setMargins(0, (8 * density).toInt(), 0, 0)
                    }
                    text = resultMessage
                    textSize = 15f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.START
                    setLineSpacing(4f, 1.2f)
                }
                dialogLayout.addView(detailsTextView)

                val scrollView = ScrollView(this).apply {
                    addView(dialogLayout)
                }

                AlertDialog.Builder(this)
                    .setTitle("Riconoscimento Lego")
                    .setView(scrollView)
                    .setPositiveButton("OK", null)
                    .setOnDismissListener {
                        runOnUiThread {
                            if (isMaster) {
                                cameraContainer.visibility = View.VISIBLE
                                localPreviewView.visibility = View.VISIBLE
                                remoteImageView.visibility = View.GONE
                            } else {
                                if (isCameraBoxVisible) {
                                    cameraContainer.visibility = View.VISIBLE
                                    localPreviewView.visibility = View.GONE
                                    remoteImageView.visibility = View.VISIBLE
                                } else {
                                    cameraContainer.visibility = View.GONE
                                    remoteImageView.visibility = View.GONE
                                }
                            }
                        }
                    }
                    .show()
            }
        }
    }

    private fun captureRemoteImage() {
        val masterPeer = synchronized(connectedPeers) { connectedPeers.values.find { it.role == "MASTER" } }
        if (masterPeer == null) {
            return
        }
        statusTextView.text = "Richiesta scatto foto remota al Master..."
        sendDataToPeer(masterPeer, 1, "CMD_TAKE_PHOTO".toByteArray())
    }

    private fun saveImageBytes(bytes: ByteArray, folder: String = "DCIM/remotecamera"): Boolean {
        if (bytes.isEmpty()) {
            Log.e("RemoteCamera", "Errore salvataggio: byte vuoti")
            return false
        }
        if (isMaster) {
            synchronized(masterCapturedPhotosList) {
                masterCapturedPhotosList.add(bytes)
                while (masterCapturedPhotosList.size > 50) {
                    masterCapturedPhotosList.removeAt(0)
                }
            }
        }
        val filename = "Remote_${System.currentTimeMillis()}.jpg"
        var imageUri: Uri? = null
        try {
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            }
            imageUri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
            if (imageUri == null) {
                Log.e("RemoteCamera", "Errore inserimento MediaStore")
                return false
            }
            val fos = contentResolver.openOutputStream(imageUri)
            if (fos != null) {
                fos.use { out ->
                    out.write(bytes)
                    out.flush()
                }
                runOnUiThread {
                    statusTextView.text = "Foto salvata!"
                }
                return true
            } else {
                contentResolver.delete(imageUri, null, null)
                Log.e("RemoteCamera", "Impossibile aprire OutputStream per $imageUri")
                return false
            }
        } catch (e: Exception) {
            Log.e("RemoteCamera", "Errore salvataggio foto: ${e.message}", e)
            if (imageUri != null) {
                try { contentResolver.delete(imageUri, null, null) } catch (ex: Exception) {}
            }
            return false
        }
    }

    private fun saveImage(bitmap: Bitmap, folder: String = "DCIM/remotecamera"): Boolean {
        val stream = ByteArrayOutputStream()
        return if (bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)) {
            val bytes = stream.toByteArray()
            saveImageBytes(bytes, folder)
        } else {
            Log.e("RemoteCamera", "Errore compressione bitmap per salvataggio")
            false
        }
    }

    private fun rememberPeerIp(ip: String) {
        val currentSet = prefs.getStringSet(PREF_KNOWN_IPS, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (currentSet.add(ip)) {
            prefs.edit().putStringSet(PREF_KNOWN_IPS, currentSet).apply()
        }
    }

    private fun startAutoReconnectionLoop() {
        thread {
            while (isReconnecting) {
                try {
                    val knownIps = prefs.getStringSet(PREF_KNOWN_IPS, emptySet()) ?: emptySet()
                    val myIp = getLocalIpAddress()
                    for (ip in knownIps) {
                        if (ip != myIp && !connectedPeers.containsKey(ip)) {
                            try {
                                val address = InetAddress.getByName(ip)
                                val socket = Socket()
                                socket.connect(InetSocketAddress(address, FIXED_PORT), 1500)
                                handleConnection(socket, false)
                            } catch (e: Exception) {
                                // Nessuna connessione possibile verso questo IP al momento
                            }
                        }
                    }
                } catch (e: Exception) {}

                if (discoveryListener == null && nsdManager != null) {
                    runOnUiThread { discoverServices() }
                }

                Thread.sleep(4000)
            }
        }
    }

    private fun startManualScan() {
        statusTextView.text = "Scansione dispositivi in corso..."
        unregisterService()
        stopDiscovery()
        thread {
            Thread.sleep(300)
            runOnUiThread {
                registerService(localPort)
                discoverServices()
            }
        }
    }

    private fun checkCameraPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            if (isMaster) {
                startCameraOnMaster()
            }
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startCameraOnMaster() {
        if (!isMaster) return
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            try {
                cameraProvider = cameraProviderFuture.get()

                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(localPreviewView.surfaceProvider)
                }

                val imageAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                activeImageCapture = imageCapture

                imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    if (isMaster) {
                        try {
                            val bitmap = imageProxy.toBitmap()
                            val rotation = imageProxy.imageInfo.rotationDegrees
                            val outBitmap = if (rotation != 0) {
                                val matrix = Matrix()
                                matrix.postRotate(rotation.toFloat())
                                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                            } else {
                                bitmap
                            }
                            val stream = ByteArrayOutputStream()
                            outBitmap.compress(Bitmap.CompressFormat.JPEG, 35, stream)
                            val bytes = stream.toByteArray()
                            lastWebPreviewBytes = bytes

                            if (connectedPeers.isNotEmpty() && isStreamingRequested) {
                                val slavePeers = synchronized(connectedPeers) {
                                    connectedPeers.values.filter { it.role == "SLAVE" }
                                }
                                for (slave in slavePeers) {
                                    try {
                                        synchronized(slave.outputStream) {
                                            slave.outputStream.writeByte(2)
                                            slave.outputStream.writeInt(bytes.size)
                                            slave.outputStream.write(bytes)
                                            slave.outputStream.flush()
                                        }
                                    } catch (e: Exception) {
                                        disconnectPeer(slave.remoteIp)
                                    }
                                }
                            }

                            if (outBitmap !== bitmap) outBitmap.recycle()
                            bitmap.recycle()
                        } catch (e: Exception) {
                            Log.e("RemoteCamera", "Analisi frame Master fallita: ${e.message}")
                        }
                    }
                    imageProxy.close()
                }

                cameraProvider?.unbindAll()
                camera = cameraProvider?.bindToLifecycle(this, currentCameraSelector, preview, imageAnalysis, imageCapture)
                enableAutofocus(true)

                runOnUiThread {
                    statusTextView.text = "Fotocamera attiva (Master in streaming agli Slave)"
                    localPreviewView.visibility = View.VISIBLE
                    remoteImageView.visibility = View.GONE
                }
            } catch (e: Exception) {
                Log.e("RemoteCamera", "Errore avvio fotocamera Master", e)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun scaleBitmapMaxDimension(bmp: Bitmap, maxDim: Int, recycleOriginal: Boolean = true): Bitmap {
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return bmp
        if (w <= maxDim && h <= maxDim) return bmp
        val scale = maxDim.toFloat() / Math.max(w, h)
        val newW = (w * scale).toInt().coerceAtLeast(1)
        val newH = (h * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bmp, newW, newH, true)
        if (recycleOriginal && scaled !== bmp && !bmp.isRecycled) {
            bmp.recycle()
        }
        return scaled
    }

    private fun makeOpaqueBitmap(bmp: Bitmap): Bitmap {
        val w = bmp.width.coerceAtLeast(1)
        val h = bmp.height.coerceAtLeast(1)
        val opaqueBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(opaqueBmp)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(bmp, 0f, 0f, null)
        if (opaqueBmp !== bmp && !bmp.isRecycled) {
            bmp.recycle()
        }
        return opaqueBmp
    }

    private fun injectExifMetadata(
        bytes: ByteArray,
        modeName: String,
        resLevel: Int = 1,
        isAf: Boolean = true,
        focusProgress: Int = 0,
        zoomProgress: Int = 0,
        extraComment: String = ""
    ): ByteArray {
        if (bytes.isEmpty()) return bytes
        return try {
            val tempFile = File.createTempFile("exif_temp_", ".jpg", cacheDir)
            tempFile.writeBytes(bytes)

            val exif = ExifInterface(tempFile.absolutePath)
            val nowStr = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date())

            exif.setAttribute(ExifInterface.TAG_MAKE, Build.MANUFACTURER)
            exif.setAttribute(ExifInterface.TAG_MODEL, Build.MODEL)
            exif.setAttribute(ExifInterface.TAG_DATETIME, nowStr)
            exif.setAttribute(ExifInterface.TAG_SOFTWARE, "RemoteCamera App")
            exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, "RemoteCamera - $modeName")

            val commentJson = JSONObject().apply {
                put("Tipo Scatto", modeName)
                put("Modello Dispositivo", "${Build.MANUFACTURER.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }} ${Build.MODEL}")
                put("Livello Risoluzione", when (resLevel) {
                    0 -> "Bassa (HD 1280)"
                    1 -> "Media (Full HD 1920)"
                    2 -> "Alta (Massima)"
                    else -> "Massima (RAW)"
                })
                put("Zoom", String.format(Locale.US, "%.1fx", 1 + zoomProgress * 0.09f))
                if (extraComment.isNotEmpty()) {
                    put("Note", extraComment)
                } else if (modeName.contains("Stacking", ignoreCase = true)) {
                    put("Intervallo Messa a Fuoco", "Sequenziale Manuale (0% -> 100%)")
                    put("Numero Foto Fusionate", "10 Foto")
                } else {
                    put("Messa a Fuoco", if (isAf) "Automatica (AF)" else "Manuale ($focusProgress%)")
                }
                put("Data e Ora", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ITALY).format(Date()))
            }
            exif.setAttribute(ExifInterface.TAG_USER_COMMENT, commentJson.toString())
            exif.saveAttributes()

            val resultBytes = tempFile.readBytes()
            tempFile.delete()
            resultBytes
        } catch (e: Exception) {
            Log.e("RemoteCamera", "Errore inserimento EXIF: ${e.message}", e)
            bytes
        }
    }

    private fun readExifMetadata(bytes: ByteArray): JSONObject {
        val json = JSONObject()
        if (bytes.isEmpty()) return json

        val tagsMap = LinkedHashMap<String, String>()

        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        val width = options.outWidth
        val height = options.outHeight
        val sizeKb = bytes.size / 1024
        val sizeStr = if (sizeKb > 1024) String.format(Locale.US, "%.2f MB", sizeKb / 1024f) else "$sizeKb KB"

        if (width > 0 && height > 0) {
            tagsMap["Risoluzione"] = "${width} x ${height} px"
        }
        tagsMap["Dimensione File"] = sizeStr

        try {
            val tempFile = File.createTempFile("exif_read_", ".jpg", cacheDir)
            tempFile.writeBytes(bytes)
            val exif = ExifInterface(tempFile.absolutePath)

            fun addIfPresent(exifTag: String, label: String) {
                val valStr = exif.getAttribute(exifTag)
                if (!valStr.isNullOrBlank() && valStr != "0") {
                    tagsMap[label] = valStr
                }
            }

            addIfPresent(ExifInterface.TAG_MAKE, "Produttore")
            addIfPresent(ExifInterface.TAG_MODEL, "Modello Fotocamera")
            addIfPresent(ExifInterface.TAG_DATETIME, "Data / Ora EXIF")
            addIfPresent(ExifInterface.TAG_IMAGE_DESCRIPTION, "Descrizione")
            addIfPresent(ExifInterface.TAG_SOFTWARE, "Software")
            addIfPresent(ExifInterface.TAG_ISO_SPEED_RATINGS, "ISO")
            addIfPresent(ExifInterface.TAG_EXPOSURE_TIME, "Esposizione")
            addIfPresent(ExifInterface.TAG_F_NUMBER, "Apertura F")
            addIfPresent(ExifInterface.TAG_FOCAL_LENGTH, "Focale")

            val userComment = exif.getAttribute(ExifInterface.TAG_USER_COMMENT)
            if (!userComment.isNullOrBlank()) {
                try {
                    val commentObj = JSONObject(userComment)
                    val keys = commentObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        tagsMap[k] = commentObj.optString(k)
                    }
                } catch (e: Exception) {
                    tagsMap["Commento Tag"] = userComment
                }
            }

            tempFile.delete()
        } catch (e: Exception) {
            Log.e("RemoteCamera", "Errore lettura EXIF: ${e.message}")
        }

        val tagsObj = JSONObject()
        for ((k, v) in tagsMap) {
            tagsObj.put(k, v)
        }
        json.put("width", width)
        json.put("height", height)
        json.put("size", sizeStr)
        json.put("tags", tagsObj)

        return json
    }

    private fun showCaptureModeBottomSheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_capture_modes, null)

        val optionSingleShot = view.findViewById<View>(R.id.optionSingleShot)
        val optionFocusStacking = view.findViewById<View>(R.id.optionFocusStacking)
        val optionAstroStacking = view.findViewById<View>(R.id.optionAstroStacking)
        val optionRecognizeLego = view.findViewById<View>(R.id.optionRecognizeLego)
        val cancelButton = view.findViewById<View>(R.id.cancelBottomSheetButton)

        optionSingleShot.setOnClickListener {
            dialog.dismiss()
            if (isMaster) {
                takeHighResPhoto(null)
            } else {
                captureRemoteImage()
            }
        }

        optionFocusStacking.setOnClickListener {
            dialog.dismiss()
            enableAutofocus(false)
            autofocusSwitch.isChecked = false
            if (isMaster) {
                takeSequentialPhotos(null, 10, 0, mutableListOf())
            } else {
                statusTextView.text = "Richiesta 10 foto in sequenza al Master..."
                sendControlMessageToMaster("CMD_TAKE_10_PHOTOS")
            }
        }

        optionAstroStacking.setOnClickListener {
            dialog.dismiss()
            showAstroStackingSettingsDialog()
        }

        optionRecognizeLego.setOnClickListener {
            dialog.dismiss()
            if (isMaster) {
                isPendingLegoRecognition = true
                takeHighResPhoto(null)
            } else {
                isPendingLegoRecognition = true
                sendControlMessageToMaster("CMD_RECOGNISE_LEGO")
            }
        }

        cancelButton.setOnClickListener {
            dialog.dismiss()
        }

        dialog.setContentView(view)
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.setBackgroundColor(Color.TRANSPARENT)
        }
        dialog.show()
    }

    private fun showAstroStackingSettingsDialog() {
        val dialog = AlertDialog.Builder(this).create()
        val view = layoutInflater.inflate(R.layout.dialog_astro_settings, null)

        val frameCountText = view.findViewById<TextView>(R.id.astroFrameCountText)
        val frameSeekBar = view.findViewById<SeekBar>(R.id.astroFrameSeekBar)
        val delayText = view.findViewById<TextView>(R.id.astroDelayText)
        val delaySeekBar = view.findViewById<SeekBar>(R.id.astroDelaySeekBar)
        val alignCheckBox = view.findViewById<CheckBox>(R.id.astroAlignCheckBox)
        val cancelButton = view.findViewById<Button>(R.id.astroCancelButton)
        val startButton = view.findViewById<Button>(R.id.astroStartButton)

        frameSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                frameCountText.text = "$progress foto"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        delaySeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                delayText.text = String.format(Locale.US, "%.1f sec", progress / 10f)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        cancelButton.setOnClickListener {
            dialog.dismiss()
        }

        startButton.setOnClickListener {
            dialog.dismiss()
            val count = frameSeekBar.progress
            val delayMs = (delaySeekBar.progress * 100L)
            val doAlign = alignCheckBox.isChecked

            if (isMaster) {
                takeAstroSequentialPhotos(null, count, 0, delayMs, doAlign, mutableListOf())
            } else {
                statusTextView.text = "Richiesta Scatto Notturno ($count foto) al Master..."
                sendControlMessageToMaster("CMD_TAKE_ASTRO:$count:$delayMs:$doAlign")
            }
        }

        dialog.setView(view)
        dialog.show()
    }

    private fun takeAstroSequentialPhotos(
        requesterPeer: PeerConnection?,
        count: Int,
        currentIndex: Int,
        delayMs: Long,
        doAlign: Boolean,
        bitmapsList: MutableList<Bitmap>
    ) {
        if (currentIndex >= count) {
            runOnUiThread {
                statusTextView.text = "Elaborazione Scatto Notturno (Astro Stacking $count foto)..."
            }
            thread {
                try {
                    val mergedBitmap = processAstroStacking(bitmapsList, doAlign)
                    if (mergedBitmap != null) {
                        val opaqueMerged = makeOpaqueBitmap(mergedBitmap)
                        val stream = ByteArrayOutputStream()
                        val compressQuality = if (currentResolutionLevel >= 3) 100 else 95
                        opaqueMerged.compress(Bitmap.CompressFormat.JPEG, compressQuality, stream)
                        var mergedBytes = stream.toByteArray()
                        if (mergedBytes.isEmpty()) {
                            val fallbackStream = ByteArrayOutputStream()
                            opaqueMerged.compress(Bitmap.CompressFormat.JPEG, 80, fallbackStream)
                            mergedBytes = fallbackStream.toByteArray()
                        }

                        mergedBytes = injectExifMetadata(
                            bytes = mergedBytes,
                            modeName = "Scatto Notturno (Astro Stacking $count Foto)",
                            extraComment = "Allineamento Stelle: $doAlign, Fotogrammi: $count, Precisione: 32-bit Float"
                        )

                        saveImageBytes(mergedBytes, "DCIM/remotecamera")
                        lastCapturedPhoto = opaqueMerged

                        if (requesterPeer != null) {
                            sendDataToPeer(requesterPeer, 3, mergedBytes)
                        } else {
                            val slaves = synchronized(connectedPeers) { connectedPeers.values.filter { it.role == "SLAVE" } }
                            for (slave in slaves) {
                                sendDataToPeer(slave, 3, mergedBytes)
                            }
                        }

                        runOnUiThread {
                            remoteImageView.setImageBitmap(opaqueMerged)
                            remoteImageView.visibility = View.VISIBLE
                            cameraContainer.visibility = View.VISIBLE
                            localPreviewView.visibility = View.GONE
                            bottomActionsBar.visibility = View.VISIBLE
                            scanButton.visibility = View.VISIBLE
                            editPhotoButton.visibility = View.VISIBLE
                            loadPhotoButton.visibility = View.VISIBLE
                            statusTextView.text = "Foto Notturna Astro Stacking ($count foto) elaborata e salvata!"
                        }
                    } else {
                        runOnUiThread {
                            statusTextView.text = "Errore elaborazione foto notturna"
                        }
                    }
                } catch (e: Throwable) {
                    Log.e("RemoteCamera", "Errore astro stacking: ${e.message}", e)
                    runOnUiThread {
                        statusTextView.text = "Errore elaborazione foto notturna"
                    }
                } finally {
                    for (bmp in bitmapsList) {
                        try { if (!bmp.isRecycled) bmp.recycle() } catch (e: Exception) {}
                    }
                    bitmapsList.clear()
                }
            }
            return
        }

        runOnUiThread {
            statusTextView.text = "Scatto Notturno ${currentIndex + 1}/$count in corso..."
        }

        thread {
            if (currentIndex > 0 && delayMs > 0) {
                Thread.sleep(delayMs)
            }

            val capture = activeImageCapture
            if (capture == null) {
                runOnUiThread {
                    takeAstroSequentialPhotos(requesterPeer, count, currentIndex + 1, delayMs, doAlign, bitmapsList)
                }
                return@thread
            }

            capture.takePicture(cameraExecutor, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    try {
                        val bitmap = image.toBitmap()
                        val rotation = image.imageInfo.rotationDegrees
                        val matrix = Matrix()
                        matrix.postRotate(rotation.toFloat())
                        val rotatedBitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                        val scaledBitmap = when (currentResolutionLevel) {
                            0 -> scaleBitmapMaxDimension(rotatedBitmap, 1280)
                            1 -> scaleBitmapMaxDimension(rotatedBitmap, 1920)
                            else -> rotatedBitmap
                        }
                        val opaqueBitmap = makeOpaqueBitmap(scaledBitmap)

                        bitmapsList.add(opaqueBitmap)

                        image.close()
                        if (!bitmap.isRecycled) bitmap.recycle()
                        if (rotatedBitmap !== scaledBitmap && rotatedBitmap !== opaqueBitmap && !rotatedBitmap.isRecycled) {
                            rotatedBitmap.recycle()
                        }

                        runOnUiThread {
                            takeAstroSequentialPhotos(requesterPeer, count, currentIndex + 1, delayMs, doAlign, bitmapsList)
                        }
                    } catch (e: Exception) {
                        Log.e("RemoteCamera", "Errore scatto notturno: ${e.message}")
                        runOnUiThread {
                            takeAstroSequentialPhotos(requesterPeer, count, currentIndex + 1, delayMs, doAlign, bitmapsList)
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.e("RemoteCamera", "Scatto foto notturna fallito: ${exception.message}")
                    runOnUiThread {
                        takeAstroSequentialPhotos(requesterPeer, count, currentIndex + 1, delayMs, doAlign, bitmapsList)
                    }
                }
            })
        }
    }

    private fun processAstroStacking(bitmaps: List<Bitmap>, doAlign: Boolean): Bitmap? {
        if (bitmaps.isEmpty()) return null
        val width = bitmaps[0].width
        val height = bitmaps[0].height
        if (width <= 0 || height <= 0) return null

        val numFrames = bitmaps.size
        val numPixels = width * height

        val offsetsX = IntArray(numFrames) { 0 }
        val offsetsY = IntArray(numFrames) { 0 }

        if (doAlign && numFrames > 1) {
            val refStars = detectStarCentroids(bitmaps[0])
            for (i in 1 until numFrames) {
                if (bitmaps[i].isRecycled) continue
                val frameStars = detectStarCentroids(bitmaps[i])
                val (dx, dy) = computeTranslationOffset(refStars, frameStars)
                offsetsX[i] = dx
                offsetsY[i] = dy
            }
        }

        val outputPixels = IntArray(numPixels)
        val frameRowPixels = Array(numFrames) { IntArray(width) }

        val rBuf = FloatArray(numFrames)
        val gBuf = FloatArray(numFrames)
        val bBuf = FloatArray(numFrames)

        for (y in 0 until height) {
            val validFrameRows = BooleanArray(numFrames)
            for (f in 0 until numFrames) {
                val bmp = bitmaps[f]
                if (bmp.isRecycled) continue
                val srcY = y + offsetsY[f]
                if (srcY in 0 until height) {
                    bmp.getPixels(frameRowPixels[f], 0, width, 0, srcY, width, 1)
                    validFrameRows[f] = true
                }
            }

            val dstRowOff = y * width
            for (x in 0 until width) {
                var sampleCount = 0
                for (f in 0 until numFrames) {
                    if (!validFrameRows[f]) continue
                    val srcX = x + offsetsX[f]
                    if (srcX in 0 until width) {
                        val p = frameRowPixels[f][srcX]
                        rBuf[sampleCount] = ((p shr 16) and 0xFF) / 255f
                        gBuf[sampleCount] = ((p shr 8) and 0xFF) / 255f
                        bBuf[sampleCount] = (p and 0xFF) / 255f
                        sampleCount++
                    }
                }

                if (sampleCount > 0) {
                    rBuf.sort(0, sampleCount)
                    gBuf.sort(0, sampleCount)
                    bBuf.sort(0, sampleCount)

                    val medianIdx = sampleCount / 2
                    val medR = rBuf[medianIdx]
                    val medG = gBuf[medianIdx]
                    val medB = bBuf[medianIdx]

                    val stretchedR = astroCurveStretch(medR)
                    val stretchedG = astroCurveStretch(medG)
                    val stretchedB = astroCurveStretch(medB)

                    val ir = (stretchedR * 255f).toInt().coerceIn(0, 255)
                    val ig = (stretchedG * 255f).toInt().coerceIn(0, 255)
                    val ib = (stretchedB * 255f).toInt().coerceIn(0, 255)

                    outputPixels[dstRowOff + x] = Color.rgb(ir, ig, ib)
                } else {
                    outputPixels[dstRowOff + x] = Color.BLACK
                }
            }
        }

        return Bitmap.createBitmap(outputPixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private data class StarPoint(val x: Float, val y: Float, val brightness: Float)

    private fun detectStarCentroids(bmp: Bitmap): List<StarPoint> {
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return emptyList()

        val maxDim = 1280
        val scale = if (w > maxDim || h > maxDim) maxDim.toFloat() / Math.max(w, h) else 1f
        val targetW = (w * scale).toInt().coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)

        val workingBmp = if (scale < 1f) {
            Bitmap.createScaledBitmap(bmp, targetW, targetH, true)
        } else {
            bmp
        }

        val sw = workingBmp.width
        val sh = workingBmp.height
        val pixels = IntArray(sw * sh)
        workingBmp.getPixels(pixels, 0, sw, 0, 0, sw, sh)

        if (workingBmp !== bmp && !workingBmp.isRecycled) {
            workingBmp.recycle()
        }

        val stars = mutableListOf<StarPoint>()
        val step = 4
        val threshold = 180f
        val invScale = 1f / scale

        for (y in step until sh - step step step) {
            val row = y * sw
            for (x in step until sw - step step step) {
                val p = pixels[row + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val luma = 0.299f * r + 0.587f * g + 0.114f * b

                if (luma > threshold) {
                    var isMax = true
                    for (dy in -step..step step step) {
                        for (dx in -step..step step step) {
                            if (dx == 0 && dy == 0) continue
                            val np = pixels[(y + dy) * sw + (x + dx)]
                            val nLuma = 0.299f * ((np shr 16) and 0xFF) + 0.587f * ((np shr 8) and 0xFF) + 0.114f * (np and 0xFF)
                            if (nLuma >= luma) {
                                isMax = false
                                break
                            }
                        }
                        if (!isMax) break
                    }
                    if (isMax) {
                        stars.add(StarPoint(x * invScale, y * invScale, luma))
                    }
                }
            }
        }
        return stars.sortedByDescending { it.brightness }.take(30)
    }

    private fun computeTranslationOffset(refStars: List<StarPoint>, frameStars: List<StarPoint>): Pair<Int, Int> {
        if (refStars.isEmpty() || frameStars.isEmpty()) return Pair(0, 0)

        val deltasX = mutableListOf<Float>()
        val deltasY = mutableListOf<Float>()

        for (ref in refStars) {
            var closestDistSq = 2500f
            var bestDx = 0f
            var bestDy = 0f

            for (fStar in frameStars) {
                val dx = ref.x - fStar.x
                val dy = ref.y - fStar.y
                val distSq = dx * dx + dy * dy
                if (distSq < closestDistSq) {
                    closestDistSq = distSq
                    bestDx = dx
                    bestDy = dy
                }
            }

            if (closestDistSq < 2500f) {
                deltasX.add(bestDx)
                deltasY.add(bestDy)
            }
        }

        if (deltasX.isEmpty()) return Pair(0, 0)

        deltasX.sort()
        deltasY.sort()
        val medianDx = deltasX[deltasX.size / 2].toInt()
        val medianDy = deltasY[deltasY.size / 2].toInt()

        return Pair(medianDx, medianDy)
    }

    private fun astroCurveStretch(v: Float): Float {
        if (v <= 0f) return 0f
        if (v >= 1f) return 1f
        val m = 0.15f
        val num = (m - 1f) * v
        val den = (2f * m - 1f) * v - m
        return if (den != 0f) (num / den).coerceIn(0f, 1f) else v
    }

    private fun takeHighResPhoto(requesterPeer: PeerConnection?) {
        val capture = activeImageCapture ?: return
        val wasStreaming = isStreamingRequested
        isStreamingRequested = false // Pausa temporanea dello streaming video per liberare banda sulla socket

        val resLevel = currentResolutionLevel
        val isAf = autofocusSwitch.isChecked
        val focusProgress = focusSeekBar.progress
        val zoomProgress = zoomSeekBar.progress

        capture.takePicture(cameraExecutor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                try {
                    val bitmap = image.toBitmap()
                    val rotation = image.imageInfo.rotationDegrees
                    val matrix = Matrix()
                    matrix.postRotate(rotation.toFloat())
                    val rotatedBitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                    val scaledBitmap = when (currentResolutionLevel) {
                        0 -> scaleBitmapMaxDimension(rotatedBitmap, 1280)
                        1 -> scaleBitmapMaxDimension(rotatedBitmap, 1920)
                        else -> rotatedBitmap
                    }
                    val opaqueBitmap = makeOpaqueBitmap(scaledBitmap)
                    val stream = ByteArrayOutputStream()
                    val compressQuality = if (currentResolutionLevel >= 3) 100 else 95
                    opaqueBitmap.compress(Bitmap.CompressFormat.JPEG, compressQuality, stream)
                    var photoBytes = stream.toByteArray()
                    if (photoBytes.isEmpty()) {
                        val fallbackStream = ByteArrayOutputStream()
                        opaqueBitmap.compress(Bitmap.CompressFormat.JPEG, 80, fallbackStream)
                        photoBytes = fallbackStream.toByteArray()
                    }
                    if (photoBytes.isEmpty()) {
                        val dummyBmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
                        val c = Canvas(dummyBmp)
                        c.drawColor(Color.WHITE)
                        val dummyStream = ByteArrayOutputStream()
                        dummyBmp.compress(Bitmap.CompressFormat.JPEG, 90, dummyStream)
                        photoBytes = dummyStream.toByteArray()
                        dummyBmp.recycle()
                    }

                    photoBytes = injectExifMetadata(photoBytes, "Scatto Singolo", resLevel, isAf, focusProgress, zoomProgress)

                    // Salva la foto locale sul Master e mostrala
                    saveImageBytes(photoBytes)
                    lastCapturedPhoto = opaqueBitmap

                    runOnUiThread {
                        remoteImageView.setImageBitmap(opaqueBitmap)
                        remoteImageView.visibility = View.VISIBLE
                        cameraContainer.visibility = View.VISIBLE
                        localPreviewView.visibility = View.GONE
                        bottomActionsBar.visibility = View.VISIBLE
                        scanButton.visibility = View.VISIBLE
                        editPhotoButton.visibility = View.VISIBLE
                        loadPhotoButton.visibility = View.VISIBLE

                        if (isPendingLegoRecognition) {
                            isPendingLegoRecognition = false
                            recognizeLegoPart()
                        }
                    }

                    // Invia la foto ad alta risoluzione allo slave richiedente (o a tutti gli slave)
                    if (requesterPeer != null) {
                        sendDataToPeer(requesterPeer, 3, photoBytes)
                        if (isPendingLegoRecognition) {
                            isPendingLegoRecognition = false
                            performLegoRecognitionForPeer(requesterPeer, opaqueBitmap)
                        }
                    } else {
                        val slaves = synchronized(connectedPeers) { connectedPeers.values.filter { it.role == "SLAVE" } }
                        for (slave in slaves) {
                            sendDataToPeer(slave, 3, photoBytes)
                        }
                        if (isPendingLegoRecognition) {
                            isPendingLegoRecognition = false
                            performLegoRecognitionForPeer(null, opaqueBitmap)
                        }
                    }

                    image.close()
                    if (!bitmap.isRecycled) bitmap.recycle()
                } catch (e: Exception) {
                    Log.e("RemoteCamera", "Errore elaborazione foto scattata: ${e.message}", e)
                } finally {
                    isStreamingRequested = wasStreaming
                }
            }

            override fun onError(exception: ImageCaptureException) {
                Log.e("RemoteCamera", "Scatto foto fallito: ${exception.message}", exception)
                isStreamingRequested = wasStreaming
            }
        })
    }

    private fun stopCamera() {
        runOnUiThread {
            try {
                cameraProvider?.unbindAll()
                camera = null
                activeImageCapture = null
            } catch (e: Exception) {}
        }
    }

    private fun stackFocusBitmaps(bitmaps: List<Bitmap>): Bitmap? {
        if (bitmaps.isEmpty()) return null
        val targetW = bitmaps[0].width
        val targetH = bitmaps[0].height
        if (targetW <= 0 || targetH <= 0) return null

        // Prepara versioni a dimensione ridotta (max 1024px) per la sola analisi di nitidezza in RAM
        val anaBitmaps = mutableListOf<Bitmap>()
        val tempBitmapsToRecycle = mutableListOf<Bitmap>()

        for (bmp in bitmaps) {
            if (bmp.isRecycled) return null
            if (bmp.width > 1024 || bmp.height > 1024) {
                val scaled = scaleBitmapMaxDimension(bmp, 1024, recycleOriginal = false)
                anaBitmaps.add(scaled)
                tempBitmapsToRecycle.add(scaled)
            } else {
                anaBitmaps.add(bmp)
            }
        }

        try {
            val anaW = anaBitmaps[0].width
            val anaH = anaBitmaps[0].height
            val n = anaBitmaps.size

            val validIndices = (0 until n).filter { anaBitmaps[it].width == anaW && anaBitmaps[it].height == anaH }
            if (validIndices.isEmpty()) return null

            val anaBlockSize = 16
            val blocksX = (anaW + anaBlockSize - 1) / anaBlockSize
            val blocksY = (anaH + anaBlockSize - 1) / anaBlockSize
            val numBlocks = blocksX * blocksY

            val sharpnessSums = Array(n) { FloatArray(numBlocks) }

            // Calcolo Laplaciano sui blocchi dell'immagine ridotta per individuare la foto più nitida in ogni punto
            for (i in validIndices) {
                val bmp = anaBitmaps[i]
                val pixels = IntArray(anaW * anaH)
                bmp.getPixels(pixels, 0, anaW, 0, 0, anaW, anaH)

                val gray = FloatArray(anaW * anaH)
                for (idx in pixels.indices) {
                    val p = pixels[idx]
                    val r = (p shr 16) and 0xff
                    val g = (p shr 8) and 0xff
                    val b = p and 0xff
                    gray[idx] = 0.299f * r + 0.587f * g + 0.114f * b
                }

                for (y in 1 until anaH - 1) {
                    val rowOff = y * anaW
                    val by = y / anaBlockSize
                    val blockRowOff = by * blocksX
                    for (x in 1 until anaW - 1) {
                        val idx = rowOff + x
                        val bx = x / anaBlockSize
                        val lap = kotlin.math.abs(
                            gray[idx - anaW] + gray[idx + anaW] + gray[idx - 1] + gray[idx + 1] - 4f * gray[idx]
                        )
                        val blockIdx = blockRowOff + bx
                        sharpnessSums[i][blockIdx] += lap
                    }
                }
            }

            val bestImageMap = IntArray(numBlocks)
            for (b in 0 until numBlocks) {
                var bestIdx = validIndices[0]
                var maxSharpness = -1f
                for (i in validIndices) {
                    val valSharpness = sharpnessSums[i][b]
                    if (valSharpness > maxSharpness) {
                        maxSharpness = valSharpness
                        bestIdx = i
                    }
                }
                bestImageMap[b] = bestIdx
            }

            // Ricostruisci l'immagine finale alla risoluzione targetW x targetH (risoluzione scelta)
            val mergedBmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(mergedBmp)
            val paint = Paint().apply {
                isAntiAlias = false
                isFilterBitmap = false
            }

            val srcRect = Rect()
            val dstRect = Rect()

            for (by in 0 until blocksY) {
                val anaY1 = by * anaBlockSize
                val anaY2 = minOf((by + 1) * anaBlockSize, anaH)

                val srcY1 = (anaY1.toFloat() / anaH * targetH).toInt()
                val srcY2 = (anaY2.toFloat() / anaH * targetH).toInt()

                for (bx in 0 until blocksX) {
                    val anaX1 = bx * anaBlockSize
                    val anaX2 = minOf((bx + 1) * anaBlockSize, anaW)

                    val srcX1 = (anaX1.toFloat() / anaW * targetW).toInt()
                    val srcX2 = (anaX2.toFloat() / anaW * targetW).toInt()

                    val bestIdx = bestImageMap[by * blocksX + bx]
                    val srcBmp = bitmaps[bestIdx]

                    if (!srcBmp.isRecycled) {
                        srcRect.set(srcX1, srcY1, srcX2, srcY2)
                        dstRect.set(srcX1, srcY1, srcX2, srcY2)

                        canvas.drawBitmap(srcBmp, srcRect, dstRect, paint)
                    }
                }
            }

            return mergedBmp
        } finally {
            for (bmp in tempBitmapsToRecycle) {
                try { bmp.recycle() } catch (e: Exception) {}
            }
        }
    }

    private fun takeSequentialPhotos(requesterPeer: PeerConnection?, count: Int, currentIndex: Int, bitmapsList: MutableList<Bitmap>) {
        if (currentIndex >= count) {
            val resLevel = currentResolutionLevel
            val zoomProgress = zoomSeekBar.progress
            runOnUiThread {
                statusTextView.text = "Fusione focus stacking (10 foto) in corso..."
            }
            thread {
                val mergedBitmap = stackFocusBitmaps(bitmapsList)
                if (mergedBitmap != null) {
                    val opaqueMerged = makeOpaqueBitmap(mergedBitmap)
                    val stream = ByteArrayOutputStream()
                    val compressQuality = if (currentResolutionLevel >= 3) 100 else 95
                    opaqueMerged.compress(Bitmap.CompressFormat.JPEG, compressQuality, stream)
                    var mergedBytes = stream.toByteArray()
                    if (mergedBytes.isEmpty()) {
                        val fallbackStream = ByteArrayOutputStream()
                        opaqueMerged.compress(Bitmap.CompressFormat.JPEG, 80, fallbackStream)
                        mergedBytes = fallbackStream.toByteArray()
                    }
                    if (mergedBytes.isEmpty()) {
                        val dummyBmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
                        val c = Canvas(dummyBmp)
                        c.drawColor(Color.WHITE)
                        val dummyStream = ByteArrayOutputStream()
                        dummyBmp.compress(Bitmap.CompressFormat.JPEG, 90, dummyStream)
                        mergedBytes = dummyStream.toByteArray()
                        dummyBmp.recycle()
                    }

                    mergedBytes = injectExifMetadata(mergedBytes, "Focus Stacking (10 Foto)", resLevel, zoomProgress = zoomProgress)

                    saveImageBytes(mergedBytes, "DCIM/remotecamera")
                    lastCapturedPhoto = opaqueMerged

                    if (requesterPeer != null) {
                        sendDataToPeer(requesterPeer, 3, mergedBytes)
                    } else {
                        val slaves = synchronized(connectedPeers) { connectedPeers.values.filter { it.role == "SLAVE" } }
                        for (slave in slaves) {
                            sendDataToPeer(slave, 3, mergedBytes)
                        }
                    }

                    runOnUiThread {
                        remoteImageView.setImageBitmap(opaqueMerged)
                        remoteImageView.visibility = View.VISIBLE
                        cameraContainer.visibility = View.VISIBLE
                        localPreviewView.visibility = View.GONE
                        bottomActionsBar.visibility = View.VISIBLE
                        scanButton.visibility = View.VISIBLE
                        editPhotoButton.visibility = View.VISIBLE
                        loadPhotoButton.visibility = View.VISIBLE
                        statusTextView.text = "Foto nitida unita (Focus Stacking) salvata e trasferita!"
                    }
                } else {
                    runOnUiThread {
                        statusTextView.text = "Errore fusione foto"
                    }
                }

                for (bmp in bitmapsList) {
                    try { bmp.recycle() } catch (e: Exception) {}
                }
            }
            return
        }

        val targetFocus = (currentIndex * 10f).coerceAtMost(100f) / 100f
        runOnUiThread {
            autofocusSwitch.isChecked = false
            focusSeekBar.visibility = View.VISIBLE
            focusSeekBar.progress = (targetFocus * 100).toInt()
        }
        setManualFocus(targetFocus)

        thread {
            Thread.sleep(300)

            val capture = activeImageCapture
            if (capture == null) {
                runOnUiThread {
                    takeSequentialPhotos(requesterPeer, count, currentIndex + 1, bitmapsList)
                }
                return@thread
            }

            capture.takePicture(cameraExecutor, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    try {
                        val bitmap = image.toBitmap()
                        val rotation = image.imageInfo.rotationDegrees
                        val matrix = Matrix()
                        matrix.postRotate(rotation.toFloat())
                        val rotatedBitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                        val scaledBitmap = when (currentResolutionLevel) {
                            0 -> scaleBitmapMaxDimension(rotatedBitmap, 1280)
                            1 -> scaleBitmapMaxDimension(rotatedBitmap, 1920)
                            else -> rotatedBitmap
                        }
                        val opaqueBitmap = makeOpaqueBitmap(scaledBitmap)

                        bitmapsList.add(opaqueBitmap)

                        image.close()
                        if (!bitmap.isRecycled) bitmap.recycle()
                        if (rotatedBitmap !== scaledBitmap && rotatedBitmap !== opaqueBitmap && !rotatedBitmap.isRecycled) {
                            rotatedBitmap.recycle()
                        }

                        takeSequentialPhotos(requesterPeer, count, currentIndex + 1, bitmapsList)
                    } catch (e: Exception) {
                        Log.e("RemoteCamera", "Errore elaborazione foto sequenziale: ${e.message}")
                        takeSequentialPhotos(requesterPeer, count, currentIndex + 1, bitmapsList)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.e("RemoteCamera", "Scatto foto sequenziale fallito: ${exception.message}")
                    takeSequentialPhotos(requesterPeer, count, currentIndex + 1, bitmapsList)
                }
            })
        }
    }

    private fun getLocalIpAddress(): String {
        try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (intf in interfaces) {
                val addrs = Collections.list(intf.inetAddresses)
                for (addr in addrs) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        return addr.hostAddress ?: "Sconosciuto"
                    }
                }
            }
        } catch (ex: Exception) { Log.e("RemoteCamera", "Error getting IP", ex) }
        return "Sconosciuto"
    }

    private fun startMasterWebServer() {
        if (isMasterWebServerRunning) return
        isMasterWebServerRunning = true
        masterWebServerThread = thread {
            try {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(8080))
                masterServerSocket = ss
                Log.d("RemoteCamera", "Server Web Master avviato su http://${getLocalIpAddress()}:8080")

                while (isMasterWebServerRunning && !ss.isClosed) {
                    try {
                        val clientSocket = ss.accept()
                        thread {
                            handleWebClient(clientSocket)
                        }
                    } catch (e: Exception) {
                        if (ss.isClosed || !isMasterWebServerRunning) break
                    }
                }
            } catch (e: Exception) {
                Log.e("RemoteCamera", "Errore Server Web Master: ${e.message}")
            } finally {
                isMasterWebServerRunning = false
            }
        }
    }

    private fun stopMasterWebServer() {
        isMasterWebServerRunning = false
        try { masterServerSocket?.close() } catch (e: Exception) {}
        masterServerSocket = null
        masterWebServerThread = null
    }

    private fun handleWebClient(socket: Socket) {
        try {
            socket.soTimeout = 5000
            val input = socket.getInputStream().bufferedReader()
            val output = DataOutputStream(socket.getOutputStream())

            val requestLine = input.readLine() ?: run {
                socket.close()
                return
            }

            val parts = requestLine.split(" ")
            if (parts.size < 2) {
                socket.close()
                return
            }
            val fullUrl = parts[1]
            val uri = Uri.parse(fullUrl)
            val path = uri.path ?: "/"

            var line: String?
            while (input.readLine().also { line = it } != null && line!!.isNotEmpty()) {}

            when (path) {
                "/", "/index.html" -> {
                    val html = getWebDashboardHtml(getLocalIpAddress())
                    val bytes = html.toByteArray(Charsets.UTF_8)
                    sendHttpResponse(output, "text/html; charset=utf-8", bytes)
                }
                "/frame" -> {
                    val bytes = lastWebPreviewBytes ?: lastCapturedPhotoBytes()
                    if (bytes != null && bytes.isNotEmpty()) {
                        sendHttpResponse(output, "image/jpeg", bytes, cacheable = false)
                    } else {
                        sendHttpResponse(output, "text/plain", "Nessun frame disponibile".toByteArray(), statusCode = 404)
                    }
                }
                "/photo" -> {
                    val bytes = lastCapturedPhotoBytes()
                    if (bytes != null && bytes.isNotEmpty()) {
                        sendHttpResponse(output, "image/jpeg", bytes)
                    } else {
                        sendHttpResponse(output, "text/plain", "Nessuna foto salvata".toByteArray(), statusCode = 404)
                    }
                }
                "/api/take_photo" -> {
                    runOnUiThread { takeHighResPhoto(null) }
                    sendHttpResponse(output, "text/plain", "Comando scatto foto eseguito sul Master".toByteArray())
                }
                "/api/take_10_photos" -> {
                    runOnUiThread {
                        enableAutofocus(false)
                        autofocusSwitch.isChecked = false
                        takeSequentialPhotos(null, 10, 0, mutableListOf())
                    }
                    sendHttpResponse(output, "text/plain", "Comando 10 foto sequenziali (Focus Stacking) avviato".toByteArray())
                }
                "/api/take_astro_photo" -> {
                    val countStr = uri.getQueryParameter("count")
                    val count = countStr?.toIntOrNull() ?: 10
                    runOnUiThread {
                        takeAstroSequentialPhotos(null, count, 0, 2000L, true, mutableListOf())
                    }
                    sendHttpResponse(output, "text/plain", "Comando Scatto Notturno Astro Stacking ($count foto) avviato".toByteArray())
                }
                "/api/switch_camera" -> {
                    runOnUiThread {
                        toggleNextCamera()
                    }
                    sendHttpResponse(output, "text/plain", "Fotocamera cambiata".toByteArray())
                }
                "/api/set_zoom" -> {
                    val valStr = uri.getQueryParameter("value")
                    val valInt = valStr?.toIntOrNull() ?: 0
                    runOnUiThread {
                        zoomSeekBar.progress = valInt
                        setZoomProgress(valInt)
                    }
                    sendHttpResponse(output, "text/plain", "Zoom impostato a $valInt%".toByteArray())
                }
                "/api/set_focus" -> {
                    val valStr = uri.getQueryParameter("value")
                    val valInt = valStr?.toIntOrNull() ?: 0
                    runOnUiThread {
                        autofocusSwitch.isChecked = false
                        focusSeekBar.visibility = View.VISIBLE
                        focusSeekBar.progress = valInt
                        setManualFocus(valInt / 100f)
                    }
                    sendHttpResponse(output, "text/plain", "Messa a fuoco impostata a $valInt%".toByteArray())
                }
                "/api/set_af" -> {
                    val enabled = uri.getQueryParameter("enabled") == "true"
                    runOnUiThread {
                        autofocusSwitch.isChecked = enabled
                        focusSeekBar.visibility = if (enabled) View.GONE else View.VISIBLE
                        enableAutofocus(enabled)
                    }
                    sendHttpResponse(output, "text/plain", "Autofocus ${if (enabled) "attivato" else "disattivato"}".toByteArray())
                }
                "/api/set_resolution" -> {
                    val levelStr = uri.getQueryParameter("level")
                    val level = levelStr?.toIntOrNull() ?: 1
                    runOnUiThread {
                        resolutionSeekBar.progress = level
                        currentResolutionLevel = level
                        resolutionLabelTextView.text = when (level) {
                            0 -> "Risoluzione: Bassa (HD)"
                            1 -> "Risoluzione: Media (Full HD)"
                            2 -> "Risoluzione: Alta (Massima)"
                            else -> "Risoluzione: Massima (RAW)"
                        }
                    }
                    sendHttpResponse(output, "text/plain", "Risoluzione impostata a livello $level".toByteArray())
                }
                "/api/recognize_lego" -> {
                    runOnUiThread {
                        isPendingLegoRecognition = true
                        takeHighResPhoto(null)
                    }
                    sendHttpResponse(output, "text/plain", "Riconoscimento Lego avviato".toByteArray())
                }
                "/api/status" -> {
                    val json = JSONObject().apply {
                        put("isMaster", isMaster)
                        put("resolutionLevel", currentResolutionLevel)
                        put("ip", getLocalIpAddress())
                    }
                    sendHttpResponse(output, "application/json", json.toString().toByteArray(Charsets.UTF_8))
                }
                "/api/photos/list" -> {
                    val array = JSONArray()
                    synchronized(masterCapturedPhotosList) {
                        for (i in 0 until masterCapturedPhotosList.size) {
                            val obj = JSONObject().apply {
                                put("id", i)
                                put("url", "/api/photos/full?id=$i")
                            }
                            array.put(obj)
                        }
                    }
                    sendHttpResponse(output, "application/json", array.toString().toByteArray(Charsets.UTF_8))
                }
                "/api/photos/full" -> {
                    val idStr = uri.getQueryParameter("id")
                    val id = idStr?.toIntOrNull() ?: -1
                    val bytes = synchronized(masterCapturedPhotosList) {
                        if (id in 0 until masterCapturedPhotosList.size) {
                            masterCapturedPhotosList[id]
                        } else null
                    }
                    if (bytes != null && bytes.isNotEmpty()) {
                        sendHttpResponse(output, "image/jpeg", bytes)
                    } else {
                        sendHttpResponse(output, "text/plain", "Foto non trovata".toByteArray(), statusCode = 404)
                    }
                }
                "/api/photos/info" -> {
                    val idStr = uri.getQueryParameter("id")
                    val id = idStr?.toIntOrNull() ?: -1
                    val bytes = synchronized(masterCapturedPhotosList) {
                        if (id in 0 until masterCapturedPhotosList.size) {
                            masterCapturedPhotosList[id]
                        } else null
                    }
                    if (bytes != null && bytes.isNotEmpty()) {
                        val infoJson = readExifMetadata(bytes)
                        sendHttpResponse(output, "application/json", infoJson.toString().toByteArray(Charsets.UTF_8))
                    } else {
                        sendHttpResponse(output, "text/plain", "Foto non trovata".toByteArray(), statusCode = 404)
                    }
                }
                else -> {
                    sendHttpResponse(output, "text/plain", "Endpoint non trovato".toByteArray(), statusCode = 404)
                }
            }
        } catch (e: Exception) {
            // Connessione chiusa o timeout client
        } finally {
            try { socket.close() } catch (e: Exception) {}
        }
    }

    private fun sendHttpResponse(out: DataOutputStream, contentType: String, data: ByteArray, statusCode: Int = 200, cacheable: Boolean = true) {
        val statusText = if (statusCode == 200) "OK" else if (statusCode == 404) "Not Found" else "Error"
        val header = StringBuilder()
        header.append("HTTP/1.1 $statusCode $statusText\r\n")
        header.append("Content-Type: $contentType\r\n")
        header.append("Content-Length: ${data.size}\r\n")
        header.append("Access-Control-Allow-Origin: *\r\n")
        if (!cacheable) {
            header.append("Cache-Control: no-store, no-cache, must-revalidate, max-age=0\r\n")
        }
        header.append("Connection: close\r\n\r\n")

        val headerBytes = header.toString().toByteArray(Charsets.UTF_8)
        out.write(headerBytes)
        out.write(data)
        out.flush()
    }

    private fun lastCapturedPhotoBytes(): ByteArray? {
        val photo = lastCapturedPhoto ?: return null
        val stream = ByteArrayOutputStream()
        return if (photo.compress(Bitmap.CompressFormat.JPEG, 90, stream)) {
            stream.toByteArray()
        } else null
    }

    private fun setZoomProgress(progress: Int) {
        val cam = camera ?: return
        val zoomState = cam.cameraInfo.zoomState.value ?: return
        val min = zoomState.minZoomRatio
        val max = zoomState.maxZoomRatio
        val ratio = min + (progress / 100f) * (max - min)
        cam.cameraControl.setZoomRatio(ratio)
        zoomLabelTextView.text = String.format(Locale.getDefault(), "Zoom: %.1fx", ratio)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun toggleNextCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            try {
                val provider = cameraProviderFuture.get()
                val cameraInfos = provider.availableCameraInfos
                if (cameraInfos.size > 1) {
                    val manager = getSystemService(CAMERA_SERVICE) as CameraManager
                    val allIds = manager.cameraIdList
                    val currentId = try {
                        camera?.cameraInfo?.let { Camera2CameraInfo.from(it).cameraId }
                    } catch (e: Exception) { null }

                    val nextId = if (currentId != null && allIds.contains(currentId)) {
                        val index = allIds.indexOf(currentId)
                        allIds[(index + 1) % allIds.size]
                    } else {
                        allIds.firstOrNull()
                    }
                    if (nextId != null) {
                        switchCameraById(nextId)
                    }
                } else {
                    currentCameraSelector = if (currentCameraSelector == CameraSelector.DEFAULT_BACK_CAMERA) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }
                    if (isMaster) {
                        startCameraOnMaster()
                    }
                }
            } catch (e: Exception) {
                Log.e("RemoteCamera", "Errore cambio fotocamera web", e)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun getWebDashboardHtml(localIp: String): String {
        return """
            <!DOCTYPE html>
            <html lang="it">
            <head>
                <meta charset="UTF-8">
                <meta name="viewport" content="width=device-width, initial-scale=1.0">
                <title>Remote Camera - Controllo Web Master</title>
                <style>
                    * { box-sizing: border-box; margin: 0; padding: 0; }
                    body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; background-color: #121212; color: #E0E0E0; display: flex; flex-direction: column; align-items: center; min-height: 100vh; padding: 16px; }
                    header { width: 100%; max-width: 800px; text-align: center; margin-bottom: 16px; padding-bottom: 12px; border-bottom: 1px solid #333; }
                    h1 { font-size: 1.5rem; color: #4CAF50; margin-bottom: 4px; }
                    .subtitle { font-size: 0.85rem; color: #AAA; }
                    .main-container { width: 100%; max-width: 800px; display: flex; flex-direction: column; gap: 16px; }
                    .preview-card { background: #1E1E1E; border-radius: 12px; padding: 12px; text-align: center; border: 1px solid #333; box-shadow: 0 4px 12px rgba(0,0,0,0.5); }
                    .preview-img { width: 100%; max-height: 480px; object-fit: contain; border-radius: 8px; background: #000; display: block; }
                    .controls-card { background: #1E1E1E; border-radius: 12px; padding: 16px; border: 1px solid #333; display: flex; flex-direction: column; gap: 16px; }
                    .btn-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(140px, 1fr)); gap: 10px; }
                    button { background: #2A2A2A; color: #FFF; border: 1px solid #444; border-radius: 8px; padding: 12px; font-weight: 600; font-size: 0.9rem; cursor: pointer; transition: all 0.2s; display: flex; align-items: center; justify-content: center; gap: 8px; }
                    button:hover { background: #3A3A3A; border-color: #4CAF50; }
                    button:active { transform: scale(0.98); }
                    button.btn-capture { background: #2E7D32; border-color: #4CAF50; }
                    button.btn-capture:hover { background: #388E3C; }
                    button.btn-stack { background: #1565C0; border-color: #2196F3; }
                    button.btn-stack:hover { background: #1976D2; }
                    button.btn-lego { background: #D84315; border-color: #FF5722; }
                    button.btn-lego:hover { background: #E64A19; }
                    .slider-group { display: flex; flex-direction: column; gap: 6px; background: #262626; padding: 10px; border-radius: 8px; }
                    .slider-label { display: flex; justify-content: space-between; font-size: 0.85rem; color: #BBB; }
                    input[type=range] { width: 100%; accent-color: #4CAF50; cursor: pointer; }
                    .toggle-row { display: flex; justify-content: space-between; align-items: center; background: #262626; padding: 10px; border-radius: 8px; font-size: 0.9rem; }
                    .status-box { background: #000; color: #00FF66; font-family: monospace; padding: 8px 12px; border-radius: 6px; font-size: 0.8rem; min-height: 36px; display: flex; align-items: center; }

                    /* Galleria Foto Scattate */
                    .gallery-card { background: #1E1E1E; border-radius: 12px; padding: 16px; border: 1px solid #333; display: flex; flex-direction: column; gap: 12px; }
                    .gallery-title { font-size: 1rem; font-weight: 600; color: #4CAF50; display: flex; justify-content: space-between; align-items: center; }
                    .gallery-count { font-size: 0.8rem; color: #AAA; }
                    .gallery-scroll { display: flex; gap: 12px; overflow-x: auto; padding: 8px 4px 12px 4px; scrollbar-width: thin; scrollbar-color: #4CAF50 #222; }
                    .gallery-item { position: relative; display: flex; flex-direction: column; align-items: center; cursor: pointer; flex-shrink: 0; }
                    .gallery-thumb { width: 120px; height: 120px; object-fit: cover; border-radius: 8px; border: 2px solid #333; transition: transform 0.2s, border-color 0.2s, box-shadow 0.2s; background: #000; }
                    .gallery-item:hover .gallery-thumb { transform: scale(1.05); border-color: #4CAF50; box-shadow: 0 4px 12px rgba(76, 175, 80, 0.4); }
                    .gallery-badge { position: absolute; top: 6px; left: 6px; background: rgba(0, 0, 0, 0.8); color: #4CAF50; font-size: 0.75rem; font-weight: 700; padding: 2px 6px; border-radius: 4px; border: 1px solid #4CAF50; }

                    /* Modal Fullscreen Overlay */
                    .modal-overlay { display: none; position: fixed; top: 0; left: 0; width: 100vw; height: 100vh; background: rgba(0, 0, 0, 0.94); z-index: 9999; justify-content: space-between; align-items: center; flex-direction: column; padding: 16px; backdrop-filter: blur(4px); }
                    .modal-overlay.active { display: flex; }
                    .modal-header { width: 100%; display: flex; justify-content: space-between; align-items: center; max-width: 1250px; padding: 4px 8px; }
                    .modal-counter { font-size: 1.1rem; font-weight: 600; color: #4CAF50; }
                    .modal-close { font-size: 2rem; color: #FFF; cursor: pointer; background: rgba(255,255,255,0.1); border-radius: 50%; width: 44px; height: 44px; display: flex; align-items: center; justify-content: center; transition: background 0.2s; user-select: none; }
                    .modal-close:hover { background: rgba(255,255,255,0.3); }
                    .modal-body { display: flex; align-items: center; justify-content: center; width: 100%; height: 100%; max-width: 1250px; position: relative; gap: 12px; }
                    .modal-nav-btn { background: rgba(255, 255, 255, 0.15); color: #FFF; border: 1px solid rgba(255, 255, 255, 0.3); font-size: 1.8rem; width: 48px; height: 48px; border-radius: 50%; cursor: pointer; display: flex; align-items: center; justify-content: center; transition: all 0.2s; user-select: none; z-index: 10000; flex-shrink: 0; }
                    .modal-nav-btn:hover { background: #4CAF50; border-color: #4CAF50; transform: scale(1.1); }
                    .modal-content-wrapper { display: flex; flex-direction: row; align-items: center; justify-content: center; max-width: 90vw; max-height: 75vh; gap: 16px; width: 100%; }
                    .modal-img-container { display: flex; justify-content: center; align-items: center; max-width: 65vw; max-height: 75vh; flex: 1; }
                    .modal-img { max-width: 100%; max-height: 75vh; object-fit: contain; border-radius: 8px; box-shadow: 0 8px 32px rgba(0,0,0,0.9); border: 1px solid #333; }
                    
                    /* Info Panel per Caratteristiche e Tag EXIF */
                    .modal-info-panel { background: #1E1E1E; border: 1px solid #333; border-radius: 12px; padding: 16px; width: 320px; max-height: 75vh; overflow-y: auto; color: #E0E0E0; font-size: 0.85rem; display: flex; flex-direction: column; gap: 10px; flex-shrink: 0; box-shadow: 0 4px 20px rgba(0,0,0,0.6); scrollbar-width: thin; scrollbar-color: #4CAF50 #222; }
                    .info-title { font-size: 1rem; font-weight: 700; color: #4CAF50; border-bottom: 1px solid #333; padding-bottom: 8px; display: flex; align-items: center; gap: 6px; }
                    .info-content { display: flex; flex-direction: column; gap: 8px; }
                    .info-row { display: flex; flex-direction: column; background: #262626; padding: 8px 10px; border-radius: 6px; border-left: 3px solid #4CAF50; }
                    .info-key { font-size: 0.75rem; color: #888; text-transform: uppercase; font-weight: 700; letter-spacing: 0.5px; }
                    .info-val { font-size: 0.9rem; color: #FFF; font-weight: 500; word-break: break-word; margin-top: 2px; }
                    .info-loading { color: #AAA; font-style: italic; text-align: center; padding: 20px 0; }
                    .info-empty { color: #888; font-style: italic; text-align: center; padding: 20px 0; }

                    @media (max-width: 768px) {
                        .modal-content-wrapper { flex-direction: column; max-height: 80vh; overflow-y: auto; }
                        .modal-img-container { max-width: 90vw; max-height: 50vh; }
                        .modal-img { max-height: 50vh; }
                        .modal-info-panel { width: 100%; max-width: 90vw; max-height: 250px; }
                    }

                    .modal-actions { margin-top: 8px; display: flex; gap: 12px; }
                </style>
            </head>
            <body>
                <header>
                    <h1>📷 Remote Camera Master</h1>
                    <div class="subtitle">Pannello di controllo fotocamera via Web (IP: $localIp:8080)</div>
                </header>
                <div class="main-container">
                    <div class="preview-card">
                        <img id="preview" class="preview-img" src="/frame" alt="Anteprima fotocamera" />
                    </div>
                    <div class="status-box" id="statusLog">Pronto per i comandi web</div>
                    <div class="controls-card">
                        <div class="btn-grid">
                            <button class="btn-capture" onclick="sendCommand('/api/take_photo')">📸 Scatta Foto</button>
                            <button class="btn-stack" onclick="sendCommand('/api/take_10_photos')">📸 10 Foto (Stack)</button>
                            <button style="background: #4A148C; border-color: #9C27B0;" onclick="sendCommand('/api/take_astro_photo')">🌌 Notturno (Astro)</button>
                            <button onclick="sendCommand('/api/switch_camera')">🔄 Cambia Camera</button>
                            <button class="btn-lego" onclick="sendCommand('/api/recognize_lego')">🧩 Riconosci Lego</button>
                        </div>
                        <div class="slider-group">
                            <div class="slider-label"><span>🔍 Zoom</span><span id="zoomVal">1.0x</span></div>
                            <input type="range" id="zoomRange" min="0" max="100" value="0" onchange="sendVal('/api/set_zoom?value=', this.value); document.getElementById('zoomVal').innerText = (1 + this.value*0.09).toFixed(1)+'x';">
                        </div>
                        <div class="slider-group">
                            <div class="slider-label"><span>🎯 Messa a Fuoco Manuale</span><span id="focusVal">0%</span></div>
                            <input type="range" id="focusRange" min="0" max="100" value="0" onchange="sendVal('/api/set_focus?value=', this.value); document.getElementById('focusVal').innerText = this.value+'%';">
                        </div>
                        <div class="toggle-row">
                            <span>🎯 Messa a Fuoco Automatica (AF)</span>
                            <input type="checkbox" id="afCheck" checked style="width:20px;height:20px;accent-color:#4CAF50;" onchange="sendVal('/api/set_af?enabled=', this.checked);">
                        </div>
                        <div class="slider-group">
                            <div class="slider-label"><span>📐 Risoluzione</span><span id="resVal">Media (Full HD)</span></div>
                            <input type="range" id="resRange" min="0" max="3" value="1" onchange="updateResLabel(this.value); sendVal('/api/set_resolution?level=', this.value);">
                        </div>
                    </div>
                    <div class="gallery-card">
                        <div class="gallery-title">
                            <span>🖼️ Foto Scattate (<span id="photoCount">0</span>)</span>
                            <span class="gallery-count">Clicca per visualizzare a schermo intero</span>
                        </div>
                        <div class="gallery-scroll" id="galleryContainer">
                            <div style="color:#888; font-size:0.85rem; padding:12px;">Nessuna foto scattata in questa sessione</div>
                        </div>
                    </div>
                </div>

                <!-- Modal Fullscreen Overlay -->
                <div id="modalOverlay" class="modal-overlay" onclick="closeModal()">
                    <div class="modal-header" onclick="event.stopPropagation();">
                        <span class="modal-counter" id="modalCounter">Foto 1 di 1</span>
                        <span class="modal-close" onclick="closeModal()">&times;</span>
                    </div>
                    <div class="modal-body" onclick="event.stopPropagation();">
                        <button class="modal-nav-btn" onclick="prevPhoto()" title="Foto precedente (Freccia Sinistra)">❮</button>
                        <div class="modal-content-wrapper">
                            <div class="modal-img-container">
                                <img id="modalImg" class="modal-img" src="" alt="Foto Pieno Schermo" />
                            </div>
                            <div class="modal-info-panel" id="modalInfoPanel">
                                <div class="info-title">📋 Caratteristiche & Tag EXIF</div>
                                <div id="modalInfoContent" class="info-content">
                                    <div class="info-loading">Caricamento tag EXIF in corso...</div>
                                </div>
                            </div>
                        </div>
                        <button class="modal-nav-btn" onclick="nextPhoto()" title="Foto successiva (Freccia Destra)">❯</button>
                    </div>
                    <div class="modal-actions" onclick="event.stopPropagation();">
                        <button onclick="downloadCurrentPhoto()">💾 Scarica Foto</button>
                        <button onclick="toggleFullscreen()">⛶ Schermo Intero</button>
                        <button onclick="closeModal()">✖ Chiudi</button>
                    </div>
                </div>

                <script>
                    const resNames = ["Bassa (HD)", "Media (Full HD)", "Alta (Massima)", "Massima (RAW)"];
                    function updateResLabel(val) {
                        document.getElementById('resVal').innerText = resNames[val] || "Sconosciuta";
                    }
                    function logMsg(msg) {
                        document.getElementById('statusLog').innerText = "[" + new Date().toLocaleTimeString() + "] " + msg;
                    }
                    function sendCommand(endpoint) {
                        logMsg("Invio comando: " + endpoint + "...");
                        fetch(endpoint, { method: 'POST' })
                            .then(r => r.text())
                            .then(txt => {
                                logMsg(txt);
                                setTimeout(refreshGallery, 800);
                            })
                            .catch(err => { logMsg("Errore: " + err); });
                    }
                    function sendVal(endpoint, val) {
                        sendCommand(endpoint + val);
                    }

                    let currentPhotos = [];
                    let currentModalIndex = -1;
                    let lastPhotoCount = -1;

                    function refreshGallery() {
                        fetch('/api/photos/list')
                            .then(r => r.json())
                            .then(list => {
                                currentPhotos = list;
                                document.getElementById('photoCount').innerText = list.length;
                                if (list.length === lastPhotoCount) return;
                                lastPhotoCount = list.length;
                                const container = document.getElementById('galleryContainer');
                                if (list.length === 0) {
                                    container.innerHTML = '<div style="color:#888; font-size:0.85rem; padding:12px;">Nessuna foto scattata in questa sessione</div>';
                                    return;
                                }
                                container.innerHTML = '';
                                for (let i = 0; i < list.length; i++) {
                                    const item = list[i];
                                    const wrapper = document.createElement('div');
                                    wrapper.className = 'gallery-item';
                                    wrapper.onclick = (function(idx) { return function() { openModal(idx); }; })(i);

                                    const img = document.createElement('img');
                                    img.className = 'gallery-thumb';
                                    img.src = item.url;
                                    img.alt = 'Foto #' + (i + 1);

                                    const badge = document.createElement('div');
                                    badge.className = 'gallery-badge';
                                    badge.innerText = '#' + (i + 1);

                                    wrapper.appendChild(img);
                                    wrapper.appendChild(badge);
                                    container.appendChild(wrapper);
                                }
                            })
                            .catch(err => console.error("Errore galleria:", err));
                    }

                    function openModal(index) {
                        if (!currentPhotos || currentPhotos.length === 0) return;
                        if (index < 0) index = 0;
                        if (index >= currentPhotos.length) index = currentPhotos.length - 1;

                        currentModalIndex = index;
                        const photo = currentPhotos[index];
                        document.getElementById('modalImg').src = photo.url;
                        document.getElementById('modalCounter').innerText = "Foto " + (index + 1) + " di " + currentPhotos.length;
                        
                        const infoContent = document.getElementById('modalInfoContent');
                        infoContent.innerHTML = '<div class="info-loading">Caricamento tag EXIF in corso...</div>';

                        document.getElementById('modalOverlay').classList.add('active');

                        fetch('/api/photos/info?id=' + photo.id)
                            .then(r => r.json())
                            .then(info => {
                                if (currentModalIndex !== index) return;
                                infoContent.innerHTML = '';
                                if (!info || !info.tags || Object.keys(info.tags).length === 0) {
                                    infoContent.innerHTML = '<div class="info-empty">Nessun tag EXIF trovato</div>';
                                    return;
                                }
                                const tags = info.tags;
                                for (const key in tags) {
                                    if (tags.hasOwnProperty(key)) {
                                        const row = document.createElement('div');
                                        row.className = 'info-row';
                                        
                                        const kEl = document.createElement('div');
                                        kEl.className = 'info-key';
                                        kEl.innerText = key;
                                        
                                        const vEl = document.createElement('div');
                                        vEl.className = 'info-val';
                                        vEl.innerText = tags[key];
                                        
                                        row.appendChild(kEl);
                                        row.appendChild(vEl);
                                        infoContent.appendChild(row);
                                    }
                                }
                            })
                            .catch(err => {
                                if (currentModalIndex === index) {
                                    infoContent.innerHTML = '<div class="info-empty">Errore caricamento dettagli</div>';
                                }
                            });
                    }

                    function closeModal() {
                        document.getElementById('modalOverlay').classList.remove('active');
                        document.getElementById('modalImg').src = "";
                        currentModalIndex = -1;
                    }

                    function prevPhoto() {
                        if (!currentPhotos || currentPhotos.length === 0) return;
                        let newIdx = currentModalIndex - 1;
                        if (newIdx < 0) newIdx = currentPhotos.length - 1;
                        openModal(newIdx);
                    }

                    function nextPhoto() {
                        if (!currentPhotos || currentPhotos.length === 0) return;
                        let newIdx = currentModalIndex + 1;
                        if (newIdx >= currentPhotos.length) newIdx = 0;
                        openModal(newIdx);
                    }

                    function downloadCurrentPhoto() {
                        if (currentModalIndex < 0 || !currentPhotos[currentModalIndex]) return;
                        const url = currentPhotos[currentModalIndex].url;
                        const a = document.createElement('a');
                        a.href = url;
                        a.download = 'RemoteCamera_Foto_' + (currentModalIndex + 1) + '_' + new Date().getTime() + '.jpg';
                        document.body.appendChild(a);
                        a.click();
                        document.body.removeChild(a);
                    }

                    function toggleFullscreen() {
                        const overlay = document.getElementById('modalOverlay');
                        if (!document.fullscreenElement) {
                            if (overlay.requestFullscreen) overlay.requestFullscreen();
                            else if (overlay.webkitRequestFullscreen) overlay.webkitRequestFullscreen();
                        } else {
                            if (document.exitFullscreen) document.exitFullscreen();
                        }
                    }

                    document.addEventListener('keydown', function(e) {
                        if (!document.getElementById('modalOverlay').classList.contains('active')) return;
                        if (e.key === 'Escape') closeModal();
                        if (e.key === 'ArrowLeft' || e.key === 'a' || e.key === 'A') prevPhoto();
                        if (e.key === 'ArrowRight' || e.key === 'd' || e.key === 'D') nextPhoto();
                    });

                    let touchStartX = 0;
                    let touchEndX = 0;
                    const modalImgEl = document.getElementById('modalImg');
                    modalImgEl.addEventListener('touchstart', function(e) {
                        touchStartX = e.changedTouches[0].screenX;
                    }, false);
                    modalImgEl.addEventListener('touchend', function(e) {
                        touchEndX = e.changedTouches[0].screenX;
                        if (touchEndX < touchStartX - 40) nextPhoto();
                        if (touchEndX > touchStartX + 40) prevPhoto();
                    }, false);

                    setInterval(() => {
                        const img = document.getElementById('preview');
                        img.src = "/frame?t=" + new Date().getTime();
                    }, 300);

                    setInterval(refreshGallery, 2000);
                    refreshGallery();
                </script>
            </body>
            </html>
        """.trimIndent()
    }

    private fun startServer() {
        thread {
            try {
                val ss = try {
                    ServerSocket().apply {
                        reuseAddress = true
                        bind(InetSocketAddress(FIXED_PORT))
                    }
                } catch (e: Exception) {
                    ServerSocket(0)
                }
                serverSocket = ss
                localPort = ss.localPort
                runOnUiThread {
                    registerService(localPort)
                    discoverServices()
                }
                while (isReconnecting && !ss.isClosed) {
                    try {
                        val client = ss.accept()
                        handleConnection(client, true)
                    } catch (e: java.net.SocketException) {
                        if (ss.isClosed || !isReconnecting) {
                            break
                        } else {
                            Log.e("RemoteCamera", "Socket error in server", e)
                        }
                    }
                }
            } catch (e: Exception) {
                if (serverSocket?.isClosed == true || !isReconnecting || e is java.net.SocketException) {
                    // Normal closure/shutdown
                } else {
                    Log.e("RemoteCamera", "Server error", e)
                }
            }
        }
    }

    private fun handleConnection(socket: Socket, isIncoming: Boolean) {
        val remoteIp = socket.inetAddress?.hostAddress ?: return

        synchronized(connectedPeers) {
            val existing = connectedPeers[remoteIp]
            if (existing != null && existing.socket.isConnected && !existing.socket.isClosed) {
                socket.close()
                return
            }
        }

        try {
            socket.tcpNoDelay = true
            socket.sendBufferSize = 512 * 1024
            socket.receiveBufferSize = 512 * 1024

            val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 64 * 1024))
            val peer = PeerConnection(socket, out, remoteIp)
            connectedPeers[remoteIp] = peer

            rememberPeerIp(remoteIp)

            runOnUiThread {
                updateConnectionStatusUI()
                if (isEditingLocally) {
                    distributePalettesToPeers()
                }
            }

            // Invia handshake iniziale con ruolo e nome dispositivo
            val myRole = if (isMaster) "MASTER" else "SLAVE"
            val handshakeMsg = "CMD_HELLO:$myRole:${Build.MODEL.replace(":", "_")}"
            sendDataToPeer(peer, 1, handshakeMsg.toByteArray())

            thread {
                readLoop(peer)
            }
        } catch (e: Exception) {
            Log.e("RemoteCamera", "Errore handshake con $remoteIp: ${e.message}", e)
            try { socket.close() } catch (ex: Exception) {}
        }
    }

    private fun readLoop(peer: PeerConnection) {
        try {
            val inputStream = DataInputStream(BufferedInputStream(peer.socket.getInputStream(), 64 * 1024))
            while (peer.isAlive && !peer.socket.isClosed && isReconnecting) {
                val type = inputStream.readByte().toInt()
                val length = inputStream.readInt()
                if (length < 0 || length > 30 * 1024 * 1024) {
                    throw IllegalStateException("Dimensione payload non valida: $length")
                }
                val payload = ByteArray(length)
                inputStream.readFully(payload)

                when (type) {
                    1 -> {
                        val message = String(payload)
                        processControlMessage(peer, message)
                    }
                    2 -> {
                        // Frame video ricevuto dal Master sullo Slave
                        if (!isMaster && isCameraBoxVisible) {
                            val bitmap = BitmapFactory.decodeByteArray(payload, 0, payload.size)
                            if (bitmap != null) {
                                runOnUiThread {
                                    val oldBitmap = lastReceivedBitmap
                                    lastReceivedBitmap = bitmap
                                    remoteImageView.setImageBitmap(bitmap)
                                    oldBitmap?.recycle()
                                }
                            }
                        }
                    }
                    3 -> {
                        // Foto ad alta risoluzione ricevuta dall'altro smartphone
                        if (payload.isNotEmpty()) {
                            networkExecutor.execute {
                                saveImageBytes(payload)
                                val bitmap = BitmapFactory.decodeByteArray(payload, 0, payload.size)
                                if (bitmap != null) {
                                    lastCapturedPhoto = bitmap
                                    runOnUiThread {
                                        remoteImageView.setImageBitmap(bitmap)
                                        remoteImageView.visibility = View.VISIBLE
                                        cameraContainer.visibility = View.VISIBLE
                                        editPhotoButton.visibility = View.VISIBLE

                                        if (isPendingLegoRecognition) {
                                            isPendingLegoRecognition = false
                                            recognizeLegoPart()
                                        }
                                    }
                                } else {
                                    Log.e("RemoteCamera", "Impossibile decodificare bitmap per visualizzazione")
                                }
                            }
                        } else {
                            Log.e("RemoteCamera", "Payload foto ricevuto vuoto (0 byte)")
                        }
                    }
                    4 -> {
                        // Risultato riconoscimento Lego con foto temporanea in memoria (senza salvataggio su disco)
                        val buffer = ByteBuffer.wrap(payload)
                        val photoLen = buffer.int
                        val photoBytes = ByteArray(photoLen)
                        buffer.get(photoBytes)
                        val tempBitmap = BitmapFactory.decodeByteArray(photoBytes, 0, photoBytes.size)

                        val strBytes = ByteArray(buffer.remaining())
                        buffer.get(strBytes)
                        val message = String(strBytes, Charsets.UTF_8)

                        val parts = message.split("::")
                        val partNum = parts.getOrNull(1) ?: ""
                        val partName = parts.getOrNull(2) ?: ""
                        val category = parts.getOrNull(3) ?: ""
                        val catId = parts.getOrNull(4) ?: ""
                        val year = parts.getOrNull(5) ?: ""
                        val confidence = parts.getOrNull(6) ?: "0"
                        val imgUrl = parts.getOrNull(7) ?: ""

                        showLegoResultDialog(tempBitmap, partNum, partName, category, catId, year, confidence, imgUrl)
                    }
                }
            }
        } catch (e: Exception) {
            if (isReconnecting && peer.isAlive) {
                Log.e("RemoteCamera", "Connessione interrotta con ${peer.remoteIp}: ${e.javaClass.simpleName} - ${e.message}")
            } else {
                Log.d("RemoteCamera", "Connessione chiusa con ${peer.remoteIp}")
            }
        } finally {
            disconnectPeer(peer.remoteIp)
        }
    }

    private fun disconnectPeer(ip: String) {
        val peer = connectedPeers.remove(ip)
        peer?.isAlive = false
        try { peer?.socket?.close() } catch (e: Exception) {}

        runOnUiThread {
            updateConnectionStatusUI()
            if (isEditingLocally) {
                distributePalettesToPeers()
            }
            if (connectedPeers.isEmpty() && !isMaster) {
                remoteImageView.setImageBitmap(null)
                lastReceivedBitmap = null
            }
        }
    }

    private fun processControlMessage(peer: PeerConnection, message: String) {
        if (message.startsWith("CMD_HELLO:")) {
            val parts = message.split(":")
            val remoteRole = parts.getOrNull(1) ?: "SLAVE"
            val remoteName = parts.getOrNull(2) ?: peer.remoteIp
            peer.role = remoteRole
            peer.deviceName = remoteName

            if (remoteRole == "MASTER" && isMaster) {
                // Uno solo diventa master: risoluzione conflitto deterministica
                val localIp = getLocalIpAddress()
                if (localIp < peer.remoteIp) {
                    runOnUiThread {
                        setMasterRole(false, broadcast = false)
                    }
                } else {
                    sendDataToPeer(peer, 1, "CMD_CLAIM_MASTER:${Build.MODEL.replace(":", "_")}".toByteArray())
                }
            } else if (remoteRole == "MASTER") {
                runOnUiThread {
                    updateRoleUI()
                    updateConnectionStatusUI()
                    if (isCameraBoxVisible) {
                        sendControlMessageToMaster("CMD_START_STREAM")
                    }
                }
            }

            runOnUiThread { updateConnectionStatusUI() }

        } else if (message.startsWith("CMD_CLAIM_MASTER") || message.startsWith("CMD_SET_ROLE:MASTER")) {
            peer.role = "MASTER"

            // Uno solo diventa master: se ero master, divento slave
            runOnUiThread {
                if (isMaster) {
                    setMasterRole(false, broadcast = false)
                } else {
                    updateRoleUI()
                }
                updateConnectionStatusUI()
                if (isCameraBoxVisible) {
                    sendControlMessageToMaster("CMD_START_STREAM")
                }
            }

        } else if (message == "CMD_SET_ROLE:SLAVE") {
            peer.role = "SLAVE"
            runOnUiThread { updateConnectionStatusUI() }

        } else if (message.startsWith("CMD_SET_RESOLUTION:")) {
            if (isMaster) {
                val level = message.substringAfter("CMD_SET_RESOLUTION:").toIntOrNull() ?: 1
                currentResolutionLevel = level
                runOnUiThread {
                    resolutionSeekBar.progress = level
                    resolutionLabelTextView.text = when (level) {
                        0 -> "Risoluzione: Bassa (HD)"
                        1 -> "Risoluzione: Media (Full HD)"
                        2 -> "Risoluzione: Alta (Massima)"
                        else -> "Risoluzione: Massima (RAW)"
                    }
                }
            }

        } else if (message.startsWith("CMD_SET_ZOOM:")) {
            if (isMaster) {
                val progress = message.substringAfter("CMD_SET_ZOOM:").toIntOrNull() ?: 0
                runOnUiThread {
                    zoomSeekBar.progress = progress
                    val cam = camera
                    if (cam != null) {
                        val zoomState = cam.cameraInfo.zoomState.value
                        if (zoomState != null) {
                            val min = zoomState.minZoomRatio
                            val max = zoomState.maxZoomRatio
                            val ratio = min + (progress / 100f) * (max - min)
                            cam.cameraControl.setZoomRatio(ratio)
                            zoomLabelTextView.text = String.format(Locale.getDefault(), "Zoom: %.1fx", ratio)
                        }
                    }
                }
            }

        } else if (message == "CMD_RECOGNISE_LEGO") {
            if (isMaster) {
                val capture = activeImageCapture
                if (capture != null) {
                    capture.takePicture(cameraExecutor, object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) {
                            try {
                                val rawBmp = image.toBitmap()
                                val rotation = image.imageInfo.rotationDegrees
                                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                                val rotatedBmp = Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true)
                                val scaledBmp = when (currentResolutionLevel) {
                                    0 -> scaleBitmapMaxDimension(rotatedBmp, 1280)
                                    1 -> scaleBitmapMaxDimension(rotatedBmp, 1920)
                                    else -> rotatedBmp
                                }
                                performLegoRecognitionForPeer(peer, scaledBmp)
                                image.close()
                                rawBmp.recycle()
                                if (rotatedBmp !== rawBmp) rotatedBmp.recycle()
                            } catch (e: Exception) {
                                Log.e("RemoteCamera", "Errore scatto per peer: ${e.message}")
                            }
                        }
                        override fun onError(exception: ImageCaptureException) {}
                    })
                }
            }

        } else if (message.startsWith("CMD_LEGO_RESULT::")) {
            val parts = message.split("::")
            val partNum = parts.getOrNull(1) ?: ""
            val partName = parts.getOrNull(2) ?: ""
            val category = parts.getOrNull(3) ?: ""
            val catId = parts.getOrNull(4) ?: ""
            val year = parts.getOrNull(5) ?: ""
            val confidence = parts.getOrNull(6) ?: "0"
            val imgUrl = parts.getOrNull(7) ?: ""

            showLegoResultDialog(lastCapturedPhoto, partNum, partName, category, catId, year, confidence, imgUrl)

        } else if (message.startsWith("CMD_LEGO_ERROR::")) {
            val errorMsg = message.substringAfter("CMD_LEGO_ERROR::")
        } else if (message == "CMD_START_STREAM") {
            if (isMaster) {
                isStreamingRequested = true
            }

        } else if (message == "CMD_STOP_STREAM") {
            if (isMaster) {
                isStreamingRequested = false
            }

        } else if (message == "CMD_TAKE_PHOTO") {
            if (isMaster) {
                takeHighResPhoto(peer)
            }

        } else if (message == "CMD_TAKE_10_PHOTOS") {
            if (isMaster) {
                enableAutofocus(false)
                takeSequentialPhotos(peer, 10, 0, mutableListOf())
            }

        } else if (message.startsWith("CMD_TAKE_ASTRO:")) {
            val parts = message.substringAfter("CMD_TAKE_ASTRO:").split(":")
            val count = parts.getOrNull(0)?.toIntOrNull() ?: 10
            val delayMs = parts.getOrNull(1)?.toLongOrNull() ?: 2000L
            val doAlign = parts.getOrNull(2)?.toBooleanStrictOrNull() ?: true
            if (isMaster) {
                runOnUiThread {
                    takeAstroSequentialPhotos(peer, count, 0, delayMs, doAlign, mutableListOf())
                }
            }

        } else if (message == "CMD_AF_ON") {
            if (isMaster) enableAutofocus(true)

        } else if (message == "CMD_AF_OFF") {
            if (isMaster) enableAutofocus(false)

        } else if (message.startsWith("CMD_FOCUS_SET:")) {
            if (isMaster) {
                val value = message.substringAfter("CMD_FOCUS_SET:").toFloatOrNull() ?: 0f
                setManualFocus(value / 100f)
            }

        } else if (message == "CMD_GET_CAMERA_LIST") {
            if (isMaster) {
                sendCameraListToPeer(peer)
            }

        } else if (message.startsWith("CMD_CAMERA_LIST:")) {
            val listString = message.substringAfter("CMD_CAMERA_LIST:")
            runOnUiThread { showRemoteCameraSelectionMenu(listString) }

        } else if (message.startsWith("CMD_SET_CAMERA_ID:")) {
            if (isMaster) {
                val cameraId = message.substringAfter("CMD_SET_CAMERA_ID:")
                runOnUiThread { switchCameraById(cameraId) }
            }

        } else if (message.startsWith("CMD_CAMERA_CHANGED:")) {
            val info = message.substringAfter("CMD_CAMERA_CHANGED:")

        } else if (message.startsWith("CMD_START_DRAWING")) {
            runOnUiThread {
                isEditingLocally = false
                fullScreenDrawingContainer.visibility = View.GONE
                backToDrawingButton.visibility = View.GONE
                slavePaletteContainer.bringToFront()
                slavePaletteContainer.visibility = View.VISIBLE

                val config = if (message.contains(":")) message.substringAfter("CMD_START_DRAWING:") else "1,2,3"
                parseAndApplyPaletteAssignment(config)
            }

        } else if (message.startsWith("CMD_SET_PALETTE_ASSIGNMENT:")) {
            val config = message.substringAfter("CMD_SET_PALETTE_ASSIGNMENT:")
            runOnUiThread {
                isEditingLocally = false
                fullScreenDrawingContainer.visibility = View.GONE
                backToDrawingButton.visibility = View.GONE
                slavePaletteContainer.bringToFront()
                slavePaletteContainer.visibility = View.VISIBLE

                parseAndApplyPaletteAssignment(config)
            }

        } else if (message.startsWith("CMD_SWAP_PALETTE:")) {
            val parts = message.substringAfter("CMD_SWAP_PALETTE:").split(":")
            val givenPalette = parts.getOrNull(0)?.toIntOrNull() ?: 1
            val takenPalette = parts.getOrNull(1)?.toIntOrNull() ?: 2
            runOnUiThread {
                if (assignedPaletteIds.contains(takenPalette)) {
                    applyPaletteVisibility(setOf(givenPalette))
                }
            }

        } else if (message == "CMD_STOP_DRAWING") {
            runOnUiThread {
                isEditingLocally = false
                stopDrawingMode()
            }

        } else if (message == "CMD_CLOSE_APP") {
            runOnUiThread {
                cleanupAndExit(broadcast = false)
            }

        } else if (message.startsWith("CMD_SET_DRAW_COLOR:")) {
            val colorStr = message.substringAfter("CMD_SET_DRAW_COLOR:")
            val colorInt = colorStr.toIntOrNull() ?: Color.RED
            runOnUiThread {
                syncColorFromRemote(colorInt)
            }

        } else if (message.startsWith("CMD_SET_DRAW_SIZE:")) {
            val sizeStr = message.substringAfter("CMD_SET_DRAW_SIZE:")
            val sizeFloat = sizeStr.toFloatOrNull() ?: 12f
            runOnUiThread {
                drawingView.setStrokeWidth(sizeFloat)
                brushSizeValueTextView.text = "${sizeFloat.toInt()} px"
                updateBrushPreview(sizeFloat.toInt())
            }
        }
    }

    private fun sendDataToPeer(peer: PeerConnection, type: Int, data: ByteArray) {
        networkExecutor.execute {
            try {
                synchronized(peer.outputStream) {
                    peer.outputStream.writeByte(type)
                    peer.outputStream.writeInt(data.size)
                    peer.outputStream.write(data)
                    peer.outputStream.flush()
                }
            } catch (e: Exception) {
                Log.e("RemoteCamera", "Errore invio a ${peer.remoteIp}: ${e.message}")
                disconnectPeer(peer.remoteIp)
            }
        }
    }

    private fun sendLegoResultToPeer(peer: PeerConnection, photoBytes: ByteArray, resultString: String) {
        networkExecutor.execute {
            try {
                val resultBytes = resultString.toByteArray(Charsets.UTF_8)
                val totalSize = 4 + photoBytes.size + resultBytes.size
                val buffer = ByteBuffer.allocate(totalSize)
                buffer.putInt(photoBytes.size)
                buffer.put(photoBytes)
                buffer.put(resultBytes)
                val payload = buffer.array()

                synchronized(peer.outputStream) {
                    peer.outputStream.writeByte(4)
                    peer.outputStream.writeInt(payload.size)
                    peer.outputStream.write(payload)
                    peer.outputStream.flush()
                }
            } catch (e: Exception) {
                Log.e("RemoteCamera", "Errore invio risultato Lego a ${peer.remoteIp}: ${e.message}")
                disconnectPeer(peer.remoteIp)
            }
        }
    }

    private fun broadcastControlMessage(message: String) {
        val peers = synchronized(connectedPeers) { connectedPeers.values.toList() }
        val data = message.toByteArray()
        for (peer in peers) {
            sendDataToPeer(peer, 1, data)
        }
    }

    private fun sendControlMessageToMaster(message: String) {
        val masterPeer = synchronized(connectedPeers) { connectedPeers.values.find { it.role == "MASTER" } }
        if (masterPeer != null) {
            sendDataToPeer(masterPeer, 1, message.toByteArray())
        } else {
            broadcastControlMessage(message)
        }
    }

    @OptIn(ExperimentalLensFacing::class, ExperimentalCamera2Interop::class)
    private fun sendCameraListToPeer(peer: PeerConnection) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            try {
                val provider = cameraProviderFuture.get()
                val cameraInfos = provider.availableCameraInfos
                val manager = getSystemService(CAMERA_SERVICE) as CameraManager
                val allIds = manager.cameraIdList

                val listString = cameraInfos.mapIndexed { _, info ->
                    val cam2Info = Camera2CameraInfo.from(info)
                    val id = cam2Info.cameraId
                    val facingInt = info.lensFacing
                    val facing = when (facingInt) {
                        CameraSelector.LENS_FACING_BACK -> "Posteriore"
                        CameraSelector.LENS_FACING_FRONT -> "Anteriore"
                        CameraSelector.LENS_FACING_EXTERNAL -> "Esterna (USB)"
                        else -> "Camera $id (Tipo $facingInt)"
                    }
                    "$facing|$id"
                }.joinToString(";")

                val existingIds = cameraInfos.map { Camera2CameraInfo.from(it).cameraId }
                val missingIds = allIds.filter { it !in existingIds }

                val missingString = missingIds.map { id ->
                    "Sconosciuta (Forzata)|$id"
                }.joinToString(";")

                val fullList = if (missingString.isEmpty()) listString else "$listString;$missingString"

                sendDataToPeer(peer, 1, "CMD_CAMERA_LIST:${if (fullList.isEmpty()) "Nessuna camera" else fullList}".toByteArray())
            } catch (e: Exception) {
                sendDataToPeer(peer, 1, "CMD_CAMERA_LIST:Errore".toByteArray())
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun showRemoteCameraSelectionMenu(listString: String) {
        if (listString == "Nessuna camera" || listString == "Errore") {
            return
        }
        val itemsData = listString.split(";")
        val displayItems = itemsData.map { it.substringBefore("|") }.toTypedArray()
        val ids = itemsData.map { it.substringAfter("|") }

        AlertDialog.Builder(this)
            .setTitle("Scegli Telecamera del Master")
            .setItems(displayItems) { _, which ->
                sendControlMessageToMaster("CMD_SET_CAMERA_ID:${ids[which]}")
            }
            .setNeutralButton("Aggiorna") { _, _ -> sendControlMessageToMaster("CMD_GET_CAMERA_LIST") }
            .show()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun switchCameraById(cameraId: String) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            try {
                val provider = cameraProviderFuture.get()
                currentCameraSelector = CameraSelector.Builder()
                    .addCameraFilter { infos ->
                        infos.filter { Camera2CameraInfo.from(it).cameraId == cameraId }
                    }.build()
                if (isMaster) {
                    startCameraOnMaster()
                }
                broadcastControlMessage("CMD_CAMERA_CHANGED:$cameraId")
            } catch (e: Exception) {
                Log.e("RemoteCamera", "Errore switch ID", e)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    @OptIn(ExperimentalLensFacing::class, ExperimentalCamera2Interop::class)
    private fun showCameraSelectionMenu() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            try {
                val provider = cameraProviderFuture.get()
                val cameraInfos = provider.availableCameraInfos
                val manager = getSystemService(CAMERA_SERVICE) as CameraManager
                val allIds = manager.cameraIdList

                val itemsData = mutableListOf<Pair<String, String>>()

                cameraInfos.forEach { info ->
                    val cam2Info = Camera2CameraInfo.from(info)
                    val id = cam2Info.cameraId
                    val facingInt = info.lensFacing
                    val name = when (facingInt) {
                        CameraSelector.LENS_FACING_BACK -> "Posteriore"
                        CameraSelector.LENS_FACING_FRONT -> "Anteriore"
                        CameraSelector.LENS_FACING_EXTERNAL -> "Esterna (USB)"
                        else -> "Camera $id (Tipo $facingInt)"
                    }
                    itemsData.add(name to id)
                }

                val existingIds = itemsData.map { it.second }
                allIds.filter { it !in existingIds }.forEach { id ->
                    itemsData.add("Sconosciuta (Forzata) $id" to id)
                }

                val displayItems = itemsData.map { it.first }.toTypedArray()

                AlertDialog.Builder(this)
                    .setTitle("Scegli Telecamera Locale (Master)")
                    .setItems(displayItems) { _, which ->
                        switchCameraById(itemsData[which].second)
                    }
                    .setNeutralButton("Aggiorna") { _, _ -> showCameraSelectionMenu() }
                    .show()
            } catch (e: Exception) {}
        }, ContextCompat.getMainExecutor(this))
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun enableAutofocus(enable: Boolean) {
        val cam = camera ?: return
        val camera2CameraControl = Camera2CameraControl.from(cam.cameraControl)
        val options = CaptureRequestOptions.Builder()
        if (enable) {
            options.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
        } else {
            options.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
        }
        camera2CameraControl.captureRequestOptions = options.build()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun setManualFocus(distance: Float) {
        val cam = camera ?: return
        val camera2CameraControl = Camera2CameraControl.from(cam.cameraControl)
        val options = CaptureRequestOptions.Builder()
        options.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
        options.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, distance * 10f)
        camera2CameraControl.captureRequestOptions = options.build()
    }

    @Volatile
    private var isClosingApp = false

    private fun broadcastControlMessageSync(message: String) {
        val peers = synchronized(connectedPeers) { connectedPeers.values.toList() }
        val data = message.toByteArray()
        for (peer in peers) {
            try {
                synchronized(peer.outputStream) {
                    peer.outputStream.writeByte(1)
                    peer.outputStream.writeInt(data.size)
                    peer.outputStream.write(data)
                    peer.outputStream.flush()
                }
            } catch (e: Exception) {}
        }
    }

    private fun cleanupAndExit(broadcast: Boolean = true) {
        if (isClosingApp) return
        isClosingApp = true
        isReconnecting = false

        thread {
            try {
                if (broadcast) {
                    try {
                        broadcastControlMessageSync("CMD_CLOSE_APP")
                        Thread.sleep(150)
                    } catch (e: Exception) {}
                }

                cameraExecutor.shutdownNow()
                networkExecutor.shutdownNow()
                runOnUiThread { cameraProvider?.unbindAll() }
                unregisterService()
                stopDiscovery()
                stopMasterWebServer()
                synchronized(connectedPeers) {
                    for (peer in connectedPeers.values) {
                        try { peer.socket.close() } catch (e: Exception) {}
                    }
                    connectedPeers.clear()
                }
                serverSocket?.close()
            } catch (e: Exception) {
            } finally {
                runOnUiThread { finishAndRemoveTask() }
            }
        }
    }

    private fun registerService(port: Int) {
        if (registrationListener != null || port <= 0) return
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = "${this@MainActivity.serviceName}-$port"
            serviceType = this@MainActivity.serviceType
            setPort(port)
        }
        registrationListener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(registeredInfo: NsdServiceInfo) {
                this@MainActivity.serviceName = registeredInfo.serviceName
            }
            override fun onRegistrationFailed(s: NsdServiceInfo, e: Int) { registrationListener = null }
            override fun onServiceUnregistered(s: NsdServiceInfo) { registrationListener = null }
            override fun onUnregistrationFailed(s: NsdServiceInfo, e: Int) { registrationListener = null }
        }
        try { nsdManager?.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, registrationListener) } catch (e: Exception) { registrationListener = null }
    }

    private fun unregisterService() {
        registrationListener?.let { try { nsdManager?.unregisterService(it) } catch (e: Exception) {} }
        registrationListener = null
    }

    private fun discoverServices() {
        if (discoveryListener != null) return
        discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(service: NsdServiceInfo) {
                if ((service.serviceType.contains("remotecamera") || service.serviceType.contains(serviceType)) && service.serviceName != serviceName) {
                    try {
                        nsdManager?.resolveService(service, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(s: NsdServiceInfo, e: Int) {}
                            override fun onServiceResolved(s: NsdServiceInfo) {
                                connectToServer(s.host, s.port)
                            }
                        })
                    } catch (e: Exception) {
                        Log.e("RemoteCamera", "Errore resolveService: ${e.message}")
                    }
                }
            }
            override fun onServiceLost(s: NsdServiceInfo) {}
            override fun onDiscoveryStopped(s: String) { discoveryListener = null }
            override fun onStartDiscoveryFailed(s: String, e: Int) { discoveryListener = null }
            override fun onStopDiscoveryFailed(s: String, e: Int) { discoveryListener = null }
        }
        try { nsdManager?.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, discoveryListener) } catch (e: Exception) { discoveryListener = null }
    }

    private fun stopDiscovery() {
        discoveryListener?.let { try { nsdManager?.stopServiceDiscovery(it) } catch (e: Exception) {} }
        discoveryListener = null
    }

    private fun connectToServer(address: InetAddress, port: Int) {
        val host = address.hostAddress ?: return
        if (host == getLocalIpAddress()) return
        if (connectedPeers.containsKey(host)) return

        thread {
            try {
                val socket = Socket()
                socket.connect(InetSocketAddress(address, port), 2500)
                handleConnection(socket, false)
            } catch (e: Exception) {
                Log.d("RemoteCamera", "Connessione fallita a $host:$port")
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            cleanupAndExit(broadcast = true)
        } else {
            isReconnecting = false
            try {
                cameraExecutor.shutdownNow()
                networkExecutor.shutdownNow()
                runOnUiThread { cameraProvider?.unbindAll() }
                unregisterService()
                stopDiscovery()
                serverSocket?.close()
            } catch (e: Exception) {}
        }
        super.onDestroy()
    }
}
