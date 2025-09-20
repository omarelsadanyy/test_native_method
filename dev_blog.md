# Build a Background Step Counter in Flutter with Platform Channels

When building Flutter apps, sometimes Dart alone isn't enough. You may need native functionality—like accessing sensors, battery info, Bluetooth, or a custom SDK.

That's where **Platform Channels** (a.k.a. Native Channels) come in. They allow Flutter to communicate with the host platform (Android/iOS, desktop, etc.) and execute native code seamlessly.

---

## 🏗 What Are Platform Channels?

Flutter runs on its own engine with Dart, but you can bridge to the host platform when needed.

Platform channels send asynchronous messages between:  

- **Flutter (Dart side)**  
- **Host platform** (Kotlin/Java for Android, Swift/Objective-C for iOS, etc.)  

👉 Think of it as a **two-way communication bridge**.  

---

## ⚡ Types of Platform Channels  

Flutter provides three types of channels:  

### 1. MethodChannel  

✅ **Best for one-time operations.**  

- **Purpose**: Invoke a native method and get a response back.  
- **Pattern**: Request → Response (like a function call).  

**Use Cases:**  
- Fetching device info (battery, OS version, etc.)  
- Triggering a single action (open camera, share a file)  

### 2. EventChannel  

✅ **Best for continuous streams of data.**  

- **Purpose**: Subscribe once and keep receiving updates.  
- **Pattern**: Stream of events over time.  

**Use Cases:**  
- Sensors (accelerometer, gyroscope, pedometer)  
- System updates (battery state, connectivity changes)  

### 3. BasicMessageChannel  

✅ **Best for flexible, bi-directional messaging.**  

- **Purpose**: Send raw, asynchronous messages (text, JSON, binary) back and forth.  
- **Pattern**: Free-form communication (no fixed method names).  

**Use Cases:**  
- Continuous two-way messaging  
- Custom protocols (status updates, commands)  

---

## 💻 Platforms & Native Languages  

Flutter supports multiple platforms and integrates with their native languages:  

- **Android** → Kotlin, Java  
- **iOS** → Swift, Objective-C  
- **Windows** → C++  
- **macOS** → Objective-C  
- **Linux** → C  

---

## 🧑‍💻 Quick Examples  

### Battery Level (MethodChannel)  

```dart
// Flutter side
static const platform = MethodChannel('battery');

Future<void> getBatteryLevel() async {
  final int level = await platform.invokeMethod('getBatteryLevel');
  print("Battery level: $level%");
}
```

```kotlin
// Android side
MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "battery")
  .setMethodCallHandler { call, result ->
    if (call.method == "getBatteryLevel") {
      val batteryLevel = getBatteryPercentage()
      result.success(batteryLevel)
    }
  }
```

### Live Chat (BasicMessageChannel)  

```dart
static const messageChannel = BasicMessageChannel<String>('chat', StringCodec());

void sendMessage(String msg) {
  messageChannel.send(msg);
}

void listenMessages() {
  messageChannel.setMessageHandler((msg) async {
    print("New message: $msg");
  });
}
```

---

## 🚶‍♂️ Real-World Implementation: Background Step Counter with Security

Let's build a production-ready step counter that demonstrates **MethodChannel**, **EventChannel**, and **security validation** working together. This app features:

- Start/stop a native foreground service (MethodChannel)
- Stream live step updates to Flutter (EventChannel)
- Input validation and data sanitization (Security)
- Handle permissions and sensor fallbacks
- Work in the background even when app is minimized

### Architecture Overview

```
Flutter (Dart)           Android (Kotlin)
┌─────────────────┐     ┌──────────────────────┐
│ Start/Stop UI   │────▶│ MainActivity         │
│                 │     │ - MethodChannel      │
├─────────────────┤     │ - EventChannel       │
│ Step Display    │◀────│ - SecurityValidator  │
│ (Real-time)     │     ├──────────────────────┤
└─────────────────┘     │ StepCounterService   │
                        │ - Foreground Service │
                        │ - Sensor Manager     │
                        │ - Step Detection     │
                        └──────────────────────┘
```

### Flutter Implementation

#### Data Model

First, let's define our step data structure:

```dart
// lib/features/counter_steps/models/step_data.dart
class StepData {
  final int steps;
  final int timestamp;
  final String sensorType;
  final String accuracy;

  const StepData({
    required this.steps,
    required this.timestamp,
    required this.sensorType,
    required this.accuracy,
  });

  factory StepData.fromJson(Map<String, dynamic> json) {
    return StepData(
      steps: (json['steps'] ?? 0) as int,
      timestamp: (json['timestamp'] ?? 0) as int,
      sensorType: (json['sensor_type'] ?? 'unknown') as String,
      accuracy: (json['accuracy'] ?? 'unknown') as String,
    );
  }
}
```

#### Error Handling

Create proper error types for better UX:

```dart
// lib/features/counter_steps/services/platform_channel_error.dart
enum PlatformChannelErrorType {
  permissionDenied,
  serviceUnavailable,
  sensorNotAvailable,
  invalidData,
  unknownError,
}

class PlatformChannelError implements Exception {
  final PlatformChannelErrorType type;
  final String message;

  const PlatformChannelError({required this.type, required this.message});

  String get userFriendlyMessage => switch (type) {
    PlatformChannelErrorType.permissionDenied => 'Please enable activity recognition permission',
    PlatformChannelErrorType.serviceUnavailable => 'Step counting is temporarily unavailable',
    PlatformChannelErrorType.sensorNotAvailable => 'This device doesn\'t support step counting',
    PlatformChannelErrorType.invalidData => 'Received invalid sensor data',
    PlatformChannelErrorType.unknownError => 'Something went wrong. Please try again',
  };
}
```

#### Platform Channel Manager

This class handles all communication with native Android:

```dart
// lib/features/counter_steps/services/platform_channel_manager.dart
class PlatformChannelManager {
  static const _base = 'com.example.step_counter';
  static const MethodChannel _method = MethodChannel('$_base/method');
  static const EventChannel _event = EventChannel('$_base/event');

  static Stream<StepData>? _cachedStream;

  // Check if we have the required permissions
  static Future<bool> checkPermissions() async {
    try {
      final result = await _method.invokeMethod<bool>('checkPermissions');
      return result ?? false;
    } on PlatformException catch (e) {
      throw PlatformChannelError.fromPlatformException(e);
    }
  }

  // Request activity recognition permissions
  static Future<bool> requestPermissions() async {
    try {
      final result = await _method.invokeMethod<bool>('requestPermissions');
      return result ?? false;
    } on PlatformException catch (e) {
      throw PlatformChannelError.fromPlatformException(e);
    }
  }

  // Start the background step counting service
  static Future<Map<String, dynamic>> startStepCountingService() async {
    try {
      final result = await _method.invokeMethod('startService');
      return Map<String, dynamic>.from(result ?? {});
    } on PlatformException catch (e) {
      throw PlatformChannelError.fromPlatformException(e);
    }
  }

  // Stop the background service
  static Future<Map<String, dynamic>> stopStepCountingService() async {
    try {
      final result = await _method.invokeMethod('stopService');
      return Map<String, dynamic>.from(result ?? {});
    } on PlatformException catch (e) {
      throw PlatformChannelError.fromPlatformException(e);
    }
  }

  // Validate sensor data before processing
  static Future<bool> validateData(Map<String, dynamic> data) async {
    try {
      final result = await _method.invokeMethod<bool>('validateData', data);
      return result ?? false;
    } on PlatformException catch (e) {
      throw PlatformChannelError.fromPlatformException(e);
    }
  }

  // Get real-time step updates as a stream
  static Stream<StepData> get stepDataStream {
    _cachedStream ??= _event
        .receiveBroadcastStream()
        .map((data) => StepData.fromJson(Map<String, dynamic>.from(data)));
    return _cachedStream!;
  }
}
```

#### UI Implementation

Simple, clean interface for controlling the step counter:

```dart
// lib/features/counter_steps/views/step_counter_home_page.dart
class StepCounterHomePage extends StatefulWidget {
  static const String routeName = "/StepCounterHomePage";
  const StepCounterHomePage({super.key});

  @override
  State<StepCounterHomePage> createState() => _StepCounterHomePageState();
}

class _StepCounterHomePageState extends State<StepCounterHomePage> {
  StepData? currentStepData;
  bool isServiceRunning = false;
  bool isInitialized = false;
  PlatformChannelError? lastError;
  StreamSubscription<StepData>? stepSubscription;

  @override
  void initState() {
    super.initState();
    _initializeApp();
  }

  Future<void> _initializeApp() async {
    try {
      // Check and request permissions if needed
      final hasPermissions = await PlatformChannelManager.checkPermissions();
      if (!hasPermissions) {
        await PlatformChannelManager.requestPermissions();
      }
      
      _setupStepDataListener();
      setState(() => isInitialized = true);
    } catch (e) {
      setState(() => lastError = e as PlatformChannelError);
    }
  }

  void _setupStepDataListener() {
    stepSubscription = PlatformChannelManager.stepDataStream.listen(
      (stepData) {
        setState(() {
          currentStepData = stepData;
          lastError = null;
        });
      },
      onError: (error) {
        setState(() => lastError = error as PlatformChannelError);
      },
    );
  }

  Future<void> _startService() async {
    try {
      final result = await PlatformChannelManager.startStepCountingService();
      if (result['success'] == true) {
        setState(() => isServiceRunning = true);
        _showSnackBar('Step counting started');
      }
    } catch (e) {
      _showSnackBar((e as PlatformChannelError).userFriendlyMessage, isError: true);
    }
  }

  Future<void> _stopService() async {
    try {
      final result = await PlatformChannelManager.stopStepCountingService();
      if (result['success'] == true) {
        setState(() => isServiceRunning = false);
        _showSnackBar('Step counting stopped');
      }
    } catch (e) {
      _showSnackBar((e as PlatformChannelError).userFriendlyMessage, isError: true);
    }
  }

  void _showSnackBar(String message, {bool isError = false}) {
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(message),
        backgroundColor: isError ? Colors.red : Colors.green,
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    if (!isInitialized) {
      return const Scaffold(
        body: Center(child: CircularProgressIndicator()),
      );
    }

    return Scaffold(
      appBar: AppBar(title: const Text('Step Counter')),
      body: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          children: [
            // Error display
            if (lastError != null)
              Container(
                width: double.infinity,
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: Colors.red.shade100,
                  borderRadius: BorderRadius.circular(8),
                ),
                child: Text(lastError!.userFriendlyMessage),
              ),
            
            const Spacer(),
            
            // Step count display
            Text(
              'Steps Today',
              style: Theme.of(context).textTheme.headlineSmall,
            ),
            const SizedBox(height: 8),
            Text(
              '${currentStepData?.steps ?? 0}',
              style: const TextStyle(
                fontSize: 48,
                fontWeight: FontWeight.bold,
                color: Colors.blue,
              ),
            ),
            
            if (currentStepData != null) ...[
              const SizedBox(height: 16),
              Text(
                'Sensor: ${currentStepData!.sensorType}',
                style: Theme.of(context).textTheme.bodySmall,
              ),
              Text(
                'Accuracy: ${currentStepData!.accuracy}',
                style: Theme.of(context).textTheme.bodySmall,
              ),
            ],
            
            const Spacer(),
            
            // Control buttons
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceEvenly,
              children: [
                ElevatedButton.icon(
                  onPressed: isServiceRunning ? null : _startService,
                  icon: const Icon(Icons.play_arrow),
                  label: const Text('Start'),
                ),
                ElevatedButton.icon(
                  onPressed: !isServiceRunning ? null : _stopService,
                  icon: const Icon(Icons.stop),
                  label: const Text('Stop'),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }

  @override
  void dispose() {
    stepSubscription?.cancel();
    super.dispose();
  }
}
```

### Android Implementation

#### Manifest Configuration

Add the required permissions and service declaration:

```xml
<!-- android/app/src/main/AndroidManifest.xml -->
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <!-- Permissions for step counting -->
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.ACTIVITY_RECOGNITION" />
    <uses-permission android:name="android.permission.BODY_SENSORS" />

    <!-- Sensor features -->
    <uses-feature android:name="android.hardware.sensor.stepcounter" android:required="false" />
    <uses-feature android:name="android.hardware.sensor.accelerometer" android:required="true" />

    <application android:label="Step Counter App">
        <activity android:name=".MainActivity" android:exported="true">
            <!-- Activity configuration -->
        </activity>

        <!-- Background step counting service -->
        <service
            android:name=".StepCounterService"
            android:enabled="true"
            android:exported="false"
            android:foregroundServiceType="health" />
    </application>
</manifest>
```

#### MainActivity: Channel Setup

Handle Flutter's method calls and set up the event stream:

```kotlin
// android/app/src/main/kotlin/com/example/native_channel_app/MainActivity.kt
class MainActivity : FlutterActivity() {
    private val METHOD_CHANNEL = "com.example.step_counter/method"
    private val EVENT_CHANNEL = "com.example.step_counter/event"
    private val REQUIRED_PERMISSIONS = arrayOf(Manifest.permission.ACTIVITY_RECOGNITION)

    override fun configureFlutterEngine(@NonNull flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        // Handle method calls from Flutter
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, METHOD_CHANNEL)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "startService" -> startStepCounterService(result)
                    "stopService" -> stopStepCounterService(result)
                    "checkPermissions" -> result.success(hasRequiredPermissions())
                    "requestPermissions" -> requestPermissions(result)
                    "validateData" -> validateInputData(call, result)
                    else -> result.notImplemented()
                }
            }

        // Set up event stream for step data
        EventChannel(flutterEngine.dartExecutor.binaryMessenger, EVENT_CHANNEL)
            .setStreamHandler(object : EventChannel.StreamHandler {
                override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
                    StepCounterService.setEventSink(events)
                }
                override fun onCancel(arguments: Any?) {
                    StepCounterService.setEventSink(null)
                }
            })
    }

    private fun startStepCounterService(result: MethodChannel.Result) {
        if (!hasRequiredPermissions()) {
            result.error("PERMISSION_DENIED", "Activity recognition permission required", null)
            return
        }

        val intent = Intent(this, StepCounterService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        result.success(mapOf("success" to true, "message" to "Service started"))
    }

    private fun stopStepCounterService(result: MethodChannel.Result) {
        stopService(Intent(this, StepCounterService::class.java))
        result.success(mapOf("success" to true, "message" to "Service stopped"))
    }

    private fun validateInputData(call: MethodCall, result: MethodChannel.Result) {
        @Suppress("UNCHECKED_CAST")
        val data = call.arguments as? Map<String, Any?>

        if (data == null) {
            result.error("INVALID_DATA", "Data cannot be null", null)
            return
        }

        val isValid = SecurityValidator.validateSensorData(data)
        result.success(mapOf("isValid" to isValid))
    }

    private fun hasRequiredPermissions(): Boolean =
        REQUIRED_PERMISSIONS.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }

    private fun requestPermissions(result: MethodChannel.Result) {
        if (hasRequiredPermissions()) {
            result.success(true)
            return
        }
        ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, 1001)
        result.success(true)
    }
}
```

#### Security Validator: Input Validation & Sanitization

Critical security component for validating platform channel data:

```kotlin
// android/app/src/main/kotlin/com/example/native_channel_app/SecurityValidator.kt
class SecurityValidator {
    companion object {
        // Validate step count values are within reasonable bounds
        fun validateStepCount(value: Any?): Boolean {
            if (value !is Number) return false
            val intValue = value.toInt()
            return intValue >= 0 && intValue <= 1000000 // Max 1M steps per session
        }

        // Validate sensor data structure and freshness
        fun validateSensorData(data: Map<String, Any?>?): Boolean {
            if (data == null) return false

            // Check required fields exist
            if (!data.containsKey("timestamp") || !data.containsKey("value")) {
                return false
            }

            // Validate timestamp freshness (within last hour)
            val timestamp = data["timestamp"] as? Long ?: return false
            val now = System.currentTimeMillis()
            if (kotlin.math.abs(now - timestamp) > 3600000) return false // 1 hour

            return true
        }

        // Sanitize string inputs to prevent injection attacks
        fun sanitizeInput(input: String?): String {
            return input?.replace(Regex("[<>\"'\${}]"), "") ?: ""
        }
    }
}
```

#### StepCounterService: The Heart of Step Detection

This foreground service handles sensor data and streams it to Flutter:

```kotlin
// android/app/src/main/kotlin/com/example/native_channel_app/StepCounterService.kt
class StepCounterService : Service(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private var stepCounterSensor: Sensor? = null
    private var accelerometerSensor: Sensor? = null
    
    private var initialStepCount: Float = -1f
    private var currentSessionSteps: Int = 0
    private var isUsingAccelerometer = false

    // Accelerometer step detection variables
    private var lastAcceleration = 0f
    private var currentAcceleration = 0f
    private var lastUpdate = 0L
    private val stepThreshold = 12f

    companion object {
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "step_counter_channel"
        private var eventSink: EventChannel.EventSink? = null

        fun setEventSink(sink: EventChannel.EventSink?) {
            eventSink = sink
        }
    }

    override fun onCreate() {
        super.onCreate()
        initializeSensors()
        createNotificationChannel()
        startForegroundService()
    }

    private fun initializeSensors() {
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        
        // Try hardware step counter first (more accurate, less battery drain)
        stepCounterSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        
        if (stepCounterSensor != null) {
            sensorManager.registerListener(this, stepCounterSensor, SensorManager.SENSOR_DELAY_NORMAL)
            Log.d("StepService", "Using hardware step counter")
        } else {
            // Fallback to accelerometer-based detection
            accelerometerSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            if (accelerometerSensor != null) {
                isUsingAccelerometer = true
                sensorManager.registerListener(this, accelerometerSensor, SensorManager.SENSOR_DELAY_UI)
                lastUpdate = System.currentTimeMillis()
                Log.d("StepService", "Using accelerometer fallback")
            } else {
                Log.e("StepService", "No suitable sensors available")
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        
        when (event.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> handleStepCounterData(event)
            Sensor.TYPE_ACCELEROMETER -> handleAccelerometerData(event)
        }
    }

    private fun handleStepCounterData(event: SensorEvent) {
        val totalSteps = event.values[0]
        
        // Initialize baseline on first reading
        if (initialStepCount < 0) {
            initialStepCount = totalSteps
        }
        
        // Calculate steps for this session
        val sessionSteps = (totalSteps - initialStepCount).toInt()
        
        // Validate step count before updating
        if (SecurityValidator.validateStepCount(sessionSteps)) {
            updateStepCount(sessionSteps)
        }
    }

    private fun handleAccelerometerData(event: SensorEvent) {
        val currentTime = System.currentTimeMillis()
        
        // Throttle processing to avoid overwhelming the CPU
        if (currentTime - lastUpdate < 100) return
        
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        
        // Calculate acceleration magnitude
        lastAcceleration = currentAcceleration
        currentAcceleration = sqrt(x * x + y * y + z * z)
        
        // Simple step detection: significant acceleration change
        val delta = currentAcceleration - lastAcceleration
        if (delta > stepThreshold) {
            currentSessionSteps++
            
            // Validate before updating
            if (SecurityValidator.validateStepCount(currentSessionSteps)) {
                updateStepCount(currentSessionSteps)
            }
        }
        
        lastUpdate = currentTime
    }

    private fun updateStepCount(steps: Int) {
        currentSessionSteps = steps
        
        // Create validated data map
        val data = mapOf(
            "steps" to steps,
            "timestamp" to System.currentTimeMillis(),
            "sensor_type" to if (isUsingAccelerometer) "accelerometer" else "step_counter",
            "accuracy" to if (isUsingAccelerometer) "medium" else "high"
        )
        
        // Validate data before sending to Flutter
        if (SecurityValidator.validateSensorData(data)) {
            eventSink?.success(data)
            updateNotification("Steps: $steps")
        } else {
            Log.w("StepService", "Invalid sensor data blocked")
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Step Counter Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Tracks your steps in the background"
            }
            
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun startForegroundService() {
        val notification = createNotification("Starting step counter...")
        startForeground(NOTIFICATION_ID, notification)
    }

    private fun createNotification(content: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Step Counter Active")
            .setContentText(content)
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()

    private fun updateNotification(content: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, createNotification(content))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Handle sensor accuracy changes if needed
    }

    override fun onDestroy() {
        super.onDestroy()
        sensorManager.unregisterListener(this)
        eventSink = null
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
```

### Key Features Explained

#### Security First Approach
The SecurityValidator ensures all data is validated before processing:
- **Step Count Validation**: Prevents unrealistic values (0-1M steps)
- **Timestamp Freshness**: Rejects stale data older than 1 hour
- **Input Sanitization**: Removes dangerous characters from strings
- **Data Structure Validation**: Ensures required fields are present

#### Dual Sensor Strategy
The service tries hardware step counter first (TYPE_STEP_COUNTER) for accuracy and battery efficiency. If unavailable, it falls back to accelerometer-based detection with a simple threshold algorithm.

#### Foreground Service
Android requires foreground services for background sensor access. The persistent notification ensures the system won't kill our service and keeps users informed.

#### Stream Communication
EventChannel creates a continuous data pipeline from Android to Flutter. Unlike MethodChannel's request-response pattern, EventChannel pushes data whenever new steps are detected.

#### Permission Handling
Modern Android requires explicit permission for activity recognition. The app checks and requests permissions before starting the service.

---

## 🚀 Running the App

```bash
git clone https://github.com/AhmedTarek-f/native-channel-app.git
cd native-channel-app
flutter pub get
flutter run
```

1. Grant Activity Recognition permission when prompted
2. Tap "Start" to begin step counting
3. Walk around to see real-time step updates
4. The service continues counting even when the app is backgrounded
5. Tap "Stop" to end the session

**Key Takeaway**: By combining MethodChannel for control operations, EventChannel for streaming data, and proper security validation, you can build sophisticated native integrations that are both powerful and secure while leveraging the full capabilities of the host platform.

---

## 📁 Complete Project

**Repository:** `https://github.com/AhmedTarek-f/native-channel-app.git`

This repository contains three complete examples:
- 🔋 **Battery Level** (MethodChannel)
- 💬 **Live Chat** (BasicMessageChannel)  
- 👟 **Step Counter** (MethodChannel + EventChannel + Security)

**Features:** All 3 channel types • Foreground services • Sensor integration • Permission handling • BLoC state management • Error handling • Security validation • Input sanitization • Data validation