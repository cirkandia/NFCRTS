package com.nfcrts.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.nfcrts.app.nfc.NfcParseResult
import com.nfcrts.app.nfc.NfcTagParser
import com.nfcrts.app.ui.NfcrtsApp
import com.nfcrts.app.ui.theme.NfcrtsTheme
import com.nfcrts.app.ui.viewmodel.HapticSignal
import com.nfcrts.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity(), NfcAdapter.ReaderCallback {

    private val viewModel: MainViewModel by viewModels()
    private var nfcAdapter: NfcAdapter? = null

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permiso gestionado por el sistema */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        requestNotificationPermissionIfNeeded()

        lifecycleScope.launch {
            viewModel.hapticEvents.collect { signal ->
                triggerVibration(signal)
            }
        }

        setContent {
            NfcrtsTheme {
                NfcrtsApp(viewModel = viewModel)
            }
        }

        handleIntentIfTagPresent(intent)
    }

    override fun onResume() {
        super.onResume()
        val adapter = nfcAdapter
        viewModel.setNfcStatus(
            available = adapter != null,
            enabled = adapter?.isEnabled == true
        )

        if (adapter != null && adapter.isEnabled) {
            val flags = NfcAdapter.FLAG_READER_NFC_A or
                NfcAdapter.FLAG_READER_NFC_B or
                NfcAdapter.FLAG_READER_NFC_F or
                NfcAdapter.FLAG_READER_NFC_V or
                NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS

            val extras = Bundle().apply {
                putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, 400)
            }
            adapter.enableReaderMode(this, this, flags, extras)
        }
    }

    override fun onPause() {
        super.onPause()
        nfcAdapter?.disableReaderMode(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntentIfTagPresent(intent)
    }

    override fun onTagDiscovered(tag: Tag) {
        val result = NfcTagParser.readTag(tag)
        runOnUiThread {
            when (result) {
                is NfcParseResult.Success -> viewModel.onNfcTagScanned(result.payload)
                is NfcParseResult.Error -> viewModel.onNfcReadError(result.reason, result.uidHex)
            }
        }
    }

    private fun handleIntentIfTagPresent(intent: Intent?) {
        val action = intent?.action ?: return
        if (action != NfcAdapter.ACTION_NDEF_DISCOVERED &&
            action != NfcAdapter.ACTION_TECH_DISCOVERED &&
            action != NfcAdapter.ACTION_TAG_DISCOVERED
        ) {
            return
        }

        val tag: Tag? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
        }
        if (tag != null) {
            lifecycleScope.launch(Dispatchers.IO) {
                onTagDiscovered(tag)
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun triggerVibration(signal: HapticSignal) {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

        if (vibrator == null || !vibrator.hasVibrator()) return

        val effect = when (signal) {
            HapticSignal.SCAN_OK -> VibrationEffect.createOneShot(90L, VibrationEffect.DEFAULT_AMPLITUDE)
            HapticSignal.WARNING -> VibrationEffect.createWaveform(longArrayOf(0L, 70L, 60L, 120L), -1)
        }
        vibrator.vibrate(effect)
    }
}
