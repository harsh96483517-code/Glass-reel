package com.harsh.glassreels

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import androidx.core.content.ContextCompat
import com.harsh.glassreels.ui.PipHub
import com.harsh.glassreels.ui.Playback
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.harsh.glassreels.ui.AppRoot
import com.harsh.glassreels.ui.AppViewModel
import com.harsh.glassreels.ui.Perm

class MainActivity : FragmentActivity() {
    private val vm: AppViewModel by viewModels()

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        updatePerm(); vm.refresh()
    }
    private val deleteLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        vm.onDeleteResult(it.resultCode == RESULT_OK)
        vm.refresh()
    }

    private fun granted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private fun updatePerm() {
        vm.perm = when {
            Build.VERSION.SDK_INT >= 33 && granted(Manifest.permission.READ_MEDIA_VIDEO) -> Perm.Granted
            Build.VERSION.SDK_INT >= 34 && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> Perm.Partial
            Build.VERSION.SDK_INT < 33 && granted(Manifest.permission.READ_EXTERNAL_STORAGE) -> Perm.Granted
            else -> Perm.Denied
        }
    }

    private fun requestPerm() {
        val list = when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            )
            Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        permLauncher.launch(list)
    }

    private var pipReceiverOn = false

    /** Play / pause button inside the Picture-in-Picture window. */
    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            if (i?.action == PipHub.ACTION) Playback.get(this@MainActivity).toggle()
        }
    }

    /** Low-memory signal from Android: drop cached thumbnails instead of being killed (matters on 2-3 GB phones). */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        com.harsh.glassreels.data.ThumbLoader.trim(level)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        PipHub.inPip = isInPictureInPictureMode
    }

    override fun onDestroy() {
        if (pipReceiverOn) { runCatching { unregisterReceiver(pipReceiver) }; pipReceiverOn = false }
        // Really closing the app (not a rotation / system recreate): stop the sound and the notification.
        if (isFinishing) Playback.get(this).stop()
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val crash = java.io.File(filesDir, "last_crash.txt")
        if (crash.exists()) { showCrash(crash); return }
        ContextCompat.registerReceiver(this, pipReceiver, IntentFilter(PipHub.ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
        pipReceiverOn = true
        enableEdgeToEdge()
        updatePerm()
        if (vm.perm == Perm.Denied) requestPerm() else vm.refresh()
        setContent {
            AppRoot(
                vm = vm,
                requestPermission = ::requestPerm,
                requestDelete = { ids ->
                    vm.createDeleteRequest(ids)?.let { deleteLauncher.launch(IntentSenderRequest.Builder(it).build()) }
                },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        val before = vm.perm
        updatePerm()
        if (vm.perm != Perm.Denied && (before != vm.perm || vm.all.isEmpty())) vm.refresh()
    }

    /** Plain-view error screen (no Glasmio) so a startup crash can be read and copied. */
    private fun showCrash(file: java.io.File) {
        val text = file.readText()
        val pad = (16 * resources.displayMetrics.density).toInt()
        val tv = android.widget.TextView(this).apply {
            this.text = text; textSize = 11f; setTextIsSelectable(true); setPadding(pad, pad, pad, pad)
        }
        val copy = android.widget.Button(this).apply {
            this.text = "Copy error"
            setOnClickListener {
                val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("crash", text))
            }
        }
        val retry = android.widget.Button(this).apply {
            this.text = "Clear and restart"
            setOnClickListener { file.delete(); recreate() }
        }
        val col = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(pad, pad * 3, pad, pad)
            addView(android.widget.TextView(context).apply { this.text = "Glass Reels crashed last time"; textSize = 18f })
            addView(copy); addView(retry)
            addView(android.widget.ScrollView(context).apply { addView(tv) })
        }
        setContentView(col)
    }
}
