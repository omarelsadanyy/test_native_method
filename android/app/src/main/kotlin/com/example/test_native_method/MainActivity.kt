package com.example.test_native_method

import android.os.Build
import androidx.annotation.NonNull
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.EventChannel

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import android.os.Build.VERSION
import android.os.Build.VERSION_CODES

// Fix the import statements - use correct package name
import com.example.test_native_method.SecurityValidator
import com.example.test_native_method.StepCounterService

class MainActivity : FlutterActivity() {
    // Step counter
    private val CHANNEL_NAME = "com.example.step_counter"
    private val METHOD_CHANNEL = "$CHANNEL_NAME/method"
    private val EVENT_CHANNEL = "$CHANNEL_NAME/event"

    private var stepMethodChannel: MethodChannel? = null
    private var stepEventChannel: EventChannel? = null
     private val REQUIRED_PERMISSIONS = arrayOf(Manifest.permission.ACTIVITY_RECOGNITION)
    private val PERMISSION_REQUEST_CODE = 1001
    

    override fun configureFlutterEngine(@NonNull flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
              // 🔹 Step counter channels
        setupStepCounterChannels(flutterEngine)
        // // Handle method calls from Flutter
        // MethodChannel(flutterEngine.dartExecutor.binaryMessenger, METHOD_CHANNEL)
        //     .setMethodCallHandler { call, result ->
        //         when (call.method) {
        //             "startService" -> startStepCounterService(result)
        //             "stopService" -> stopStepCounterService(result)
        //             "checkPermissions" -> result.success(hasRequiredPermissions())
        //             "requestPermissions" -> requestPermissions(result)
        //             "validateData" -> validateInputData(call, result)
        //             else -> result.notImplemented()
        //         }
        //     }

        // // Set up event stream for step data
        // EventChannel(flutterEngine.dartExecutor.binaryMessenger, EVENT_CHANNEL)
        //     .setStreamHandler(object : EventChannel.StreamHandler {
        //         override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
        //             StepCounterService.setEventSink(events)
        //         }
        //         override fun onCancel(arguments: Any?) {
        //             StepCounterService.setEventSink(null)
        //         }
        //     })
    }
       
     private fun setupStepCounterChannels(engine: FlutterEngine) {
        stepMethodChannel = MethodChannel(engine.dartExecutor.binaryMessenger, METHOD_CHANNEL)
        stepMethodChannel?.setMethodCallHandler { call: MethodCall, result: MethodChannel.Result ->
            handleStepMethodCall(call, result)
        }

        stepEventChannel = EventChannel(engine.dartExecutor.binaryMessenger, EVENT_CHANNEL)
        stepEventChannel?.setStreamHandler(object : EventChannel.StreamHandler {
            override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
                StepCounterService.setEventSink(events)
            }

            override fun onCancel(arguments: Any?) {
                StepCounterService.setEventSink(null)
            }
        })
    }
    private fun handleStepMethodCall(call: MethodCall, result: MethodChannel.Result) {
        try {
            when (call.method) {
                "startService" -> startStepCounterService(result)
                "stopService" -> stopStepCounterService(result)
                "checkPermissions" -> checkPermissions(result)
                "requestPermissions" -> requestStepPermissions(result)
                "validateData" -> validateInputData(call, result)
                else -> result.notImplemented()
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Error handling method call: ${call.method}", e)
            result.error("PLATFORM_ERROR", e.message, null)
        }
    }
     private fun startStepCounterService(result: MethodChannel.Result) {
        if (!hasRequiredPermissions()) {
            result.error("PERMISSION_DENIED", "Required permissions not granted", null)
            return
        }

        try {
            val intent = Intent(this, StepCounterService::class.java)
            if (VERSION.SDK_INT >= VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            result.success(mapOf("success" to true, "message" to "Service started"))
        } catch (e: Exception) {
            result.error("SERVICE_ERROR", "Failed to start service: ${e.message}", null)
        }
    }

    private fun stopStepCounterService(result: MethodChannel.Result) {
        try {
            val intent = Intent(this, StepCounterService::class.java)
            stopService(intent)
            result.success(mapOf("success" to true, "message" to "Service stopped"))
        } catch (e: Exception) {
            result.error("SERVICE_ERROR", "Failed to stop service: ${e.message}", null)
        }
    }

    private fun hasRequiredPermissions(): Boolean =
        REQUIRED_PERMISSIONS.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }

    private fun checkPermissions(result: MethodChannel.Result) {
        result.success(hasRequiredPermissions())
    }

    private fun requestStepPermissions(result: MethodChannel.Result) {
        if (hasRequiredPermissions()) {
            result.success(true)
            return
        }
        ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, PERMISSION_REQUEST_CODE)
        result.success(true)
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
override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CODE) {
            // Handle permission results if needed
        }
    }
    // private fun startStepCounterService(result: MethodChannel.Result) {
    //     if (!hasRequiredPermissions()) {
    //         result.error("PERMISSION_DENIED", "Required permissions not granted", null)
    //         return
    //     }

    //     val intent = Intent(this, StepCounterService::class.java)
    //     if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
    //         startForegroundService(intent)
    //     } else {
    //         startService(intent)
    //     }
    //     result.success(mapOf("success" to true, "message" to "Service started"))
    // }

    // private fun stopStepCounterService(result: MethodChannel.Result) {
    //     stopService(Intent(this, StepCounterService::class.java))
    //     result.success(mapOf("success" to true, "message" to "Service stopped"))
    // }

    // private fun validateInputData(call: MethodCall, result: MethodChannel.Result) {
    //     @Suppress("UNCHECKED_CAST")
    //     val data = call.arguments as? Map<String, Any?>

    //     if (data == null) {
    //         result.error("INVALID_DATA", "Data cannot be null", null)
    //         return
    //     }

    //     val isValid = SecurityValidator.validateSensorData(data)
    //     result.success(mapOf("isValid" to isValid))
    // }

    // private fun hasRequiredPermissions(): Boolean =
    //     REQUIRED_PERMISSIONS.all {
    //         ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    //     }

    // private fun requestPermissions(result: MethodChannel.Result) {
    //     if (hasRequiredPermissions()) {
    //         result.success(true)
    //         return
    //     }
    //     ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, 1001)
    //     result.success(true)
    // }
}
