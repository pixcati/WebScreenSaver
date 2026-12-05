package cn.pixcat.webscreensaver

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {

    private lateinit var adapter: EntryAdapter
    private var entries: MutableList<Entry> = mutableListOf()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        entries = EntryStore.loadEntries(this)

        val listView = findViewById<RecyclerView>(R.id.list_urls)
        val emptyView = findViewById<TextView>(R.id.text_empty)
        adapter = EntryAdapter(
            entries = entries,
            isDream = { it.id == EntryStore.activeDreamId(this) },
            isWallpaper = { it.id == EntryStore.activeWallpaperId(this) },
            onToggleDream = { entry ->
                EntryStore.setActiveDreamId(this, entry.id)
                adapter.notifyDataSetChanged()
            },
            onToggleWallpaper = { entry ->
                EntryStore.setActiveWallpaperId(this, entry.id)
                adapter.notifyDataSetChanged()
            },
            onOpen = { entry ->
                if (entry.type == EntryType.WEB) {
                    startActivity(WebViewActivity.intent(this, entry))
                } else {
                    startActivity(PreviewActivity.intent(this, entry))
                }
            },
            onEdit = { entry -> showEditDialog(entry) },
            onDelete = { entry -> showDeleteDialog(entry) }
        )
        listView.layoutManager = LinearLayoutManager(this)
        listView.adapter = adapter
        refreshEmptyState(emptyView)

        findViewById<Button>(R.id.btn_open_dream_settings).setOnClickListener {
            openDreamSettings()
        }
        findViewById<Button>(R.id.btn_open_wallpaper_picker).setOnClickListener {
            openWallpaperPicker()
        }
        findViewById<Button>(R.id.btn_add_url).setOnClickListener {
            showEditDialog(null)
        }
        findViewById<Button>(R.id.btn_clear_data).setOnClickListener {
            showClearDialog()
        }
    }

    override fun onResume() {
        super.onResume()
        entries = EntryStore.loadEntries(this)
        adapter.update(entries)
        refreshEmptyState(findViewById(R.id.text_empty))
    }

    private fun refreshEmptyState(emptyView: TextView) {
        val listView = findViewById<RecyclerView>(R.id.list_urls)
        val empty = entries.isEmpty()
        emptyView.visibility = if (empty) View.VISIBLE else View.GONE
        listView.visibility = if (empty) View.GONE else View.VISIBLE
    }

    private fun openDreamSettings() {
        val intent = Intent(android.provider.Settings.ACTION_DREAM_SETTINGS)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.toast_no_dream_settings, Toast.LENGTH_LONG).show()
        }
    }

    private fun openWallpaperPicker() {
        val intent = Intent(Intent.ACTION_SET_WALLPAPER)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.toast_no_wallpaper_picker, Toast.LENGTH_LONG).show()
        }
    }

    private fun showEditDialog(entry: Entry?) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_entry_edit, null)
        val typeGroup = view.findViewById<MaterialButtonToggleGroup>(R.id.group_type)
        val nameEdit = view.findViewById<TextInputEditText>(R.id.edit_name)
        val urlEdit = view.findViewById<TextInputEditText>(R.id.edit_url)
        val imageOptions = view.findViewById<View>(R.id.image_options)
        val videoOptions = view.findViewById<View>(R.id.video_options)
        val imageModeGroup = view.findViewById<MaterialButtonToggleGroup>(R.id.group_image_mode)
        val imageIntervalLayout = view.findViewById<TextInputLayout>(R.id.layout_image_interval)
        val imageIntervalEdit = view.findViewById<TextInputEditText>(R.id.edit_image_interval)
        val imageScaleGroup = view.findViewById<MaterialButtonToggleGroup>(R.id.group_image_scale)
        val videoModeGroup = view.findViewById<MaterialButtonToggleGroup>(R.id.group_video_mode)
        val videoIntervalLayout = view.findViewById<TextInputLayout>(R.id.layout_video_interval)
        val videoIntervalEdit = view.findViewById<TextInputEditText>(R.id.edit_video_interval)
        val videoMuteSwitch = view.findViewById<SwitchMaterial>(R.id.switch_video_mute)

        typeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            imageOptions.visibility = if (checkedId == R.id.btn_type_image) View.VISIBLE else View.GONE
            videoOptions.visibility = if (checkedId == R.id.btn_type_video) View.VISIBLE else View.GONE
        }
        imageModeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            imageIntervalLayout.visibility =
                if (checkedId == R.id.btn_image_slideshow) View.VISIBLE else View.GONE
        }
        videoModeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            videoIntervalLayout.visibility =
                if (checkedId == R.id.btn_video_slideshow) View.VISIBLE else View.GONE
        }

        if (entry != null) {
            nameEdit.setText(entry.name)
            urlEdit.setText(entry.url)
            when (entry.type) {
                EntryType.WEB -> typeGroup.check(R.id.btn_type_web)
                EntryType.IMAGE -> {
                    typeGroup.check(R.id.btn_type_image)
                    imageModeGroup.check(
                        if (entry.imageMode == ImageMode.SLIDESHOW) R.id.btn_image_slideshow
                        else R.id.btn_image_single
                    )
                    imageIntervalEdit.setText(entry.imageIntervalSec.toString())
                    imageScaleGroup.check(
                        if (entry.imageScale == ImageScale.FILL) R.id.btn_image_fill
                        else R.id.btn_image_fit
                    )
                }
                EntryType.VIDEO -> {
                    typeGroup.check(R.id.btn_type_video)
                    videoModeGroup.check(
                        if (entry.videoMode == VideoMode.SLIDESHOW) R.id.btn_video_slideshow
                        else R.id.btn_video_loop
                    )
                    videoIntervalEdit.setText(entry.videoIntervalSec.toString())
                    videoMuteSwitch.isChecked = entry.videoMuted
                }
            }
        } else {
            typeGroup.check(R.id.btn_type_web)
            imageModeGroup.check(R.id.btn_image_single)
            imageScaleGroup.check(R.id.btn_image_fit)
            videoModeGroup.check(R.id.btn_video_loop)
        }
        imageIntervalLayout.visibility =
            if (imageModeGroup.checkedButtonId == R.id.btn_image_slideshow) View.VISIBLE else View.GONE
        videoIntervalLayout.visibility =
            if (videoModeGroup.checkedButtonId == R.id.btn_video_slideshow) View.VISIBLE else View.GONE

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(if (entry == null) R.string.dialog_add_title else R.string.dialog_edit_title)
            .setView(view)
            .setPositiveButton(R.string.btn_ok, null)
            .setNegativeButton(R.string.btn_cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = nameEdit.text.toString().trim()
                val url = urlEdit.text.toString().trim()
                if (url.isEmpty()) {
                    urlEdit.error = getString(R.string.toast_url_empty)
                    return@setOnClickListener
                }
                val uri = Uri.parse(url)
                if ((!uri.scheme.equals("http", ignoreCase = true) &&
                        !uri.scheme.equals("https", ignoreCase = true)) || uri.host.isNullOrBlank()) {
                    urlEdit.error = getString(R.string.toast_url_invalid)
                    return@setOnClickListener
                }
                urlEdit.error = null
                val displayName = name.ifEmpty { url }
                val type = when (typeGroup.checkedButtonId) {
                    R.id.btn_type_image -> EntryType.IMAGE
                    R.id.btn_type_video -> EntryType.VIDEO
                    else -> EntryType.WEB
                }
                val imageMode = if (imageModeGroup.checkedButtonId == R.id.btn_image_slideshow) {
                    ImageMode.SLIDESHOW
                } else {
                    ImageMode.SINGLE
                }
                val imageInterval = if (imageMode == ImageMode.SLIDESHOW) {
                    imageIntervalEdit.text.toString().toIntOrNull() ?: 10
                } else {
                    entry?.imageIntervalSec ?: 10
                }
                val imageScale = if (imageScaleGroup.checkedButtonId == R.id.btn_image_fill) {
                    ImageScale.FILL
                } else {
                    ImageScale.FIT
                }
                val videoMode = if (videoModeGroup.checkedButtonId == R.id.btn_video_slideshow) {
                    VideoMode.SLIDESHOW
                } else {
                    VideoMode.LOOP
                }
                val videoInterval = if (videoMode == VideoMode.SLIDESHOW) {
                    videoIntervalEdit.text.toString().toIntOrNull() ?: 5
                } else {
                    entry?.videoIntervalSec ?: 5
                }
                val videoMuted = videoMuteSwitch.isChecked
                val base = entry ?: Entry(EntryStore.newId(), displayName, url)
                val saved = base.copy(
                    name = displayName,
                    url = url,
                    type = type,
                    imageMode = imageMode,
                    imageIntervalSec = imageInterval.coerceIn(3, 3600),
                    imageScale = imageScale,
                    videoMode = videoMode,
                    videoIntervalSec = videoInterval.coerceIn(0, 3600),
                    videoMuted = videoMuted
                )
                if (entry == null) {
                    entries.add(saved)
                } else {
                    val idx = entries.indexOfFirst { it.id == entry.id }
                    if (idx >= 0) entries[idx] = saved
                }
                EntryStore.saveEntries(this, entries)
                adapter.update(entries)
                refreshEmptyState(findViewById(R.id.text_empty))
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showDeleteDialog(entry: Entry) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_delete_title)
            .setMessage(entry.name + "\n" + entry.url)
            .setPositiveButton(R.string.btn_ok) { _, _ ->
                entries.removeAll { it.id == entry.id }
                EntryStore.saveEntries(this, entries)
                if (EntryStore.activeDreamId(this) == entry.id) {
                    val first = entries.firstOrNull()
                    if (first != null) EntryStore.setActiveDreamId(this, first.id)
                }
                if (EntryStore.activeWallpaperId(this) == entry.id) {
                    val first = entries.firstOrNull()
                    if (first != null) EntryStore.setActiveWallpaperId(this, first.id)
                }
                adapter.update(entries)
                refreshEmptyState(findViewById(R.id.text_empty))
                Toast.makeText(this, R.string.toast_deleted, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.btn_cancel, null)
            .show()
    }

    private fun showClearDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_clear_title)
            .setMessage(R.string.dialog_clear_msg)
            .setPositiveButton(R.string.btn_ok) { _, _ ->
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()
                val wv = WebView(this)
                wv.clearCache(true)
                wv.destroy()
                Toast.makeText(this, R.string.toast_cleared, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.btn_cancel, null)
            .show()
    }
}

class EntryAdapter(
    private var entries: List<Entry>,
    private val isDream: (Entry) -> Boolean,
    private val isWallpaper: (Entry) -> Boolean,
    private val onToggleDream: (Entry) -> Unit,
    private val onToggleWallpaper: (Entry) -> Unit,
    private val onOpen: (Entry) -> Unit,
    private val onEdit: (Entry) -> Unit,
    private val onDelete: (Entry) -> Unit
) : RecyclerView.Adapter<EntryAdapter.Holder>() {

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val badge: TextView = view.findViewById(R.id.text_badge)
        val name: TextView = view.findViewById(R.id.text_name)
        val url: TextView = view.findViewById(R.id.text_url)
        val dreamChip: MaterialButton = view.findViewById(R.id.chip_dream)
        val wallpaperChip: MaterialButton = view.findViewById(R.id.chip_wallpaper)
        val open: MaterialButton = view.findViewById(R.id.btn_open_config)
        val edit: MaterialButton = view.findViewById(R.id.btn_edit)
        val delete: MaterialButton = view.findViewById(R.id.btn_delete)
    }

    fun update(newEntries: List<Entry>) {
        entries = newEntries
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_entry, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val entry = entries[position]
        val ctx = holder.itemView.context
        holder.badge.text = when (entry.type) {
            EntryType.WEB -> ctx.getString(R.string.type_web)
            EntryType.IMAGE -> ctx.getString(R.string.type_image)
            EntryType.VIDEO -> ctx.getString(R.string.type_video)
        }
        holder.name.text = entry.name
        holder.url.text = entry.url
        holder.dreamChip.isChecked = isDream(entry)
        holder.wallpaperChip.isChecked = isWallpaper(entry)
        holder.dreamChip.icon =
            if (isDream(entry)) AppCompatResources.getDrawable(ctx, R.drawable.ic_check) else null
        holder.wallpaperChip.icon =
            if (isWallpaper(entry)) AppCompatResources.getDrawable(ctx, R.drawable.ic_check) else null
        holder.dreamChip.setOnClickListener { onToggleDream(entry) }
        holder.wallpaperChip.setOnClickListener { onToggleWallpaper(entry) }
        holder.open.setIconResource(
            if (entry.type == EntryType.WEB) R.drawable.ic_open else R.drawable.ic_preview
        )
        holder.open.contentDescription = ctx.getString(
            if (entry.type == EntryType.WEB) R.string.btn_open_config else R.string.btn_preview
        )
        holder.open.setOnClickListener { onOpen(entry) }
        holder.edit.setOnClickListener { onEdit(entry) }
        holder.delete.setOnClickListener { onDelete(entry) }
    }

    override fun getItemCount(): Int = entries.size
}
