package com.example.btcontroller

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var audioManager: AudioManager
    private var bassBoost: BassBoost? = null
    private var equalizer: Equalizer? = null
    private lateinit var statusText: TextView

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) loadPairedDevices()
        else Toast.makeText(this, "يجب الموافقة على صلاحية البلوتوث", Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        bassBoost = try { BassBoost(0, 0).apply { enabled = true } } catch (e: Exception) { null }
        equalizer = try { Equalizer(0, 0).apply { enabled = true } } catch (e: Exception) { null }

        val scroll = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }
        scroll.addView(layout)

        val title = TextView(this).apply {
            text = "التحكم في سماعة البلوتوث"
            textSize = 22f
            setPadding(0, 0, 0, 24)
        }
        layout.addView(title)

        statusText = TextView(this).apply {
            textSize = 15f
            setPadding(0, 0, 0, 24)
        }
        layout.addView(statusText)

        layout.addView(Button(this).apply {
            text = "تحديث قائمة السماعات"
            setOnClickListener { checkBluetoothPermission() }
        })

        layout.addView(Button(this).apply {
            text = "فتح إعدادات البلوتوث"
            setOnClickListener { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
        })

        val mediaHeader = TextView(this).apply {
            text = "التحكم في التشغيل والصوت"
            textSize = 18f
            setPadding(0, 32, 0, 12)
        }
        layout.addView(mediaHeader)

        layout.addView(Button(this).apply {
            text = "تشغيل / إيقاف مؤقت"
            setOnClickListener { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        })
        layout.addView(Button(this).apply {
            text = "المقطع التالي"
            setOnClickListener { sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }
        })
        layout.addView(Button(this).apply {
            text = "المقطع السابق"
            setOnClickListener { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        })
        layout.addView(Button(this).apply {
            text = "رفع الصوت +"
            setOnClickListener {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            }
        })
        layout.addView(Button(this).apply {
            text = "خفض الصوت -"
            setOnClickListener {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            }
        })
        layout.addView(Button(this).apply {
            text = "كتم / إلغاء الكتم"
            setOnClickListener {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
            }
        })

        val bassLabel = TextView(this).apply {
            text = "قوة الـ Bass:"
            textSize = 16f
            setPadding(0, 32, 0, 8)
        }
        layout.addView(bassLabel)

        layout.addView(SeekBar(this).apply {
            max = 1000
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    try { bassBoost?.setStrength(progress.toShort()) } catch (_: Exception) {}
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })

        equalizer?.let { eq ->
            val eqHeader = TextView(this).apply {
                text = "أنماط الصوت (Equalizer):"
                textSize = 16f
                setPadding(0, 32, 0, 8)
            }
            layout.addView(eqHeader)
            val count = eq.numberOfPresets.toInt()
            for (i in 0 until count) {
                val presetName = eq.getPresetName(i.toShort())
                layout.addView(Button(this).apply {
                    text = presetName
                    setOnClickListener {
                        try {
                            eq.usePreset(i.toShort())
                            Toast.makeText(this@MainActivity, "تم تفعيل نمط: $presetName", Toast.LENGTH_SHORT).show()
                        } catch (_: Exception) {}
                    }
                })
            }
        }

        setContentView(scroll)
        checkBluetoothPermission()
    }

    private fun checkBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            loadPairedDevices()
        }
    }

    private fun getBatteryLevel(device: BluetoothDevice): Int {
        return try {
            val method = device.javaClass.getMethod("getBatteryLevel")
            (method.invoke(device) as? Int) ?: -1
        } catch (_: Exception) {
            -1
        }
    }

    private fun loadPairedDevices() {
        val btManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter? = btManager.adapter
        val devices = try { adapter?.bondedDevices } catch (_: SecurityException) { null }
        if (devices.isNullOrEmpty()) {
            statusText.text = "لا توجد سماعات بلوتوث مقترنة حاليًا."
            return
        }
        val lines = devices.joinToString("\n") { d ->
            val bat = getBatteryLevel(d)
            val batText = if (bat in 0..100) " (البطارية: $bat%)" else ""
            "• ${d.name}$batText"
        }
        statusText.text = "السماعات المقترنة:\n$lines"
    }

    private fun sendMediaKey(keyCode: Int) {
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    override fun onDestroy() {
        bassBoost?.release()
        equalizer?.release()
        super.onDestroy()
    }
}
