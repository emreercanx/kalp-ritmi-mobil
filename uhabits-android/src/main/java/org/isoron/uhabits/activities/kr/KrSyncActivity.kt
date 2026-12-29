/*
 * Kalp Ritmi — Obsidian senkronu ve yedekleme ekranı.
 */
package org.isoron.uhabits.activities.kr

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.MenuItem
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.documentfile.provider.DocumentFile
import org.isoron.uhabits.HabitsApplication
import org.isoron.uhabits.R
import org.isoron.uhabits.activities.AndroidThemeSwitcher
import org.isoron.uhabits.core.models.PaletteColor
import org.isoron.uhabits.utils.applyRootViewInsets
import org.isoron.uhabits.utils.buildToolbar
import org.isoron.uhabits.utils.currentTheme
import org.isoron.uhabits.utils.setupToolbar

class KrSyncActivity : AppCompatActivity() {
    private lateinit var status: TextView
    private lateinit var folderLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val component = (application as HabitsApplication).component
        AndroidThemeSwitcher(this, component.preferences).apply()
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.background = obtainStyledAttributes(intArrayOf(android.R.attr.windowBackground)).let {
            val d = it.getDrawable(0); it.recycle(); d
        }
        val toolbar = root.buildToolbar()
        root.addView(toolbar)
        root.setupToolbar(
            toolbar = toolbar,
            title = getString(R.string.kr_sync_title),
            color = PaletteColor(17),
            theme = root.currentTheme(),
            displayHomeAsUpEnabled = true
        )
        val scroll = ScrollView(this)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(dp(16f), dp(12f), dp(16f), dp(24f))
        scroll.addView(content)
        root.applyRootViewInsets()
        setContentView(root)

        folderLabel = TextView(this)
        folderLabel.textSize = 14f
        content.addView(folderLabel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8f) })

        content.addView(button(R.string.kr_pick_folder) { pickFolder() })
        content.addView(button(R.string.kr_sync_now) { runOnBackground { KrSyncEngine.autoSyncOnOpen(this) } })
        content.addView(button(R.string.kr_export_obsidian) { runOnBackground { KrSyncEngine.writeExportPayload(this, KrSyncEngine.buildExportPayload(this)) } })
        content.addView(button(R.string.kr_import_obsidian) { runOnBackground { KrSyncEngine.applyImport(this, KrSyncEngine.readVault(this)) } })
        content.addView(button(R.string.kr_export_json) { runOnBackground { KrSyncEngine.exportJson(this) } })
        content.addView(button(R.string.kr_export_csv) { runOnBackground { KrSyncEngine.exportCsv(this) } })

        status = TextView(this)
        status.textSize = 13f
        status.setPadding(0, dp(12f), 0, 0)
        content.addView(status)

        val info = TextView(this)
        info.textSize = 12f
        info.setTextColor(0xFF888888.toInt())
        info.setPadding(0, dp(16f), 0, 0)
        info.text = getString(R.string.kr_sync_info)
        content.addView(info)
        updateFolderLabel()
    }

    private fun runOnBackground(task: () -> String) {
        status.text = "Çalışıyor…"
        // Model erişimi ve RecyclerView/komut bildirimleri ana iş parçacığında yapılmalıdır.
        try {
            val result = task()
            status.text = result
            updateFolderLabel()
        } catch (e: Throwable) {
            status.text = "Hata: ${e.message}"
        }
    }

    private fun button(res: Int, action: () -> Unit): Button {
        val b = Button(this)
        b.text = getString(res)
        b.isAllCaps = false
        b.setOnClickListener { action() }
        return b
    }

    private fun updateFolderLabel() {
        val uri = KrSyncEngine.treeUri(this)
        folderLabel.text = if (uri == null) getString(R.string.kr_no_folder) else getString(R.string.kr_selected_folder) + ": " + (DocumentFile.fromTreeUri(this, uri)?.name ?: uri.toString())
    }

    private fun pickFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        startActivityForResult(intent, REQ_FOLDER)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_FOLDER && resultCode == RESULT_OK && data?.data != null) {
            val uri: Uri = data.data!!
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } catch (_: Throwable) {
            }
            KrSyncEngine.setTreeUri(this, uri)
            updateFolderLabel()
            status.text = "Klasör seçildi. Bundan sonra uygulamaya her giriş ve çıkışta otomatik senkron yapılır."
            runOnBackground { KrSyncEngine.autoSyncOnOpen(this) }
        }
    }

    private fun dp(v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    companion object {
        private const val REQ_FOLDER = 501
    }
}
