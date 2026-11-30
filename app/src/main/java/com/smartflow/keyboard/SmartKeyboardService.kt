package com.smartflow.keyboard

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject

data class ClipItem(
    val id: String,
    var text: String,
    var folder: String,
    var pinned: Boolean = false
)

object ClipboardRepo {
    private const val PREF = "smartflow_clips_pref"
    private const val KEY_FOLDERS = "folders_json"
    private const val KEY_CLIPS = "clips_json"
    private const val KEY_ROTATE = "auto_rotate"

    fun getFolders(ctx: Context): MutableList<String> {
        val sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY_FOLDERS, null)
        if (raw == null) {
            val defaults = mutableListOf("Image Prompts", "Scripts", "General")
            saveFolders(ctx, defaults)
            return defaults
        }
        val arr = JSONArray(raw)
        val list = mutableListOf<String>()
        for (i in 0 until arr.length()) list.add(arr.getString(i))
        return list
    }

    fun saveFolders(ctx: Context, folders: List<String>) {
        val arr = JSONArray()
        folders.forEach { arr.put(it) }
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putString(KEY_FOLDERS, arr.toString()).apply()
    }

    fun getClips(ctx: Context): MutableList<ClipItem> {
        val sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY_CLIPS, "[]") ?: "[]"
        val arr = JSONArray(raw)
        val list = mutableListOf<ClipItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(
                ClipItem(
                    id = o.getString("id"),
                    text = o.getString("text"),
                    folder = o.optString("folder", "General"),
                    pinned = o.optBoolean("pinned", false)
                )
            )
        }
        return list
    }

    fun saveClips(ctx: Context, clips: List<ClipItem>) {
        val arr = JSONArray()
        clips.forEach {
            val o = JSONObject().apply {
                put("id", it.id)
                put("text", it.text)
                put("folder", it.folder)
                put("pinned", it.pinned)
            }
            arr.put(o)
        }
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putString(KEY_CLIPS, arr.toString()).apply()
    }

    fun addClip(ctx: Context, folder: String, text: String) {
        val folders = getFolders(ctx)
        if (!folders.contains(folder)) {
            folders.add(folder)
            saveFolders(ctx, folders)
        }
        val clips = getClips(ctx)
        clips.add(ClipItem(System.nanoTime().toString(), text, folder, false))
        saveClips(ctx, clips)
    }

    fun bulkAdd(ctx: Context, folder: String, lines: List<String>) {
        val folders = getFolders(ctx)
        if (!folders.contains(folder)) {
            folders.add(folder)
            saveFolders(ctx, folders)
        }
        val clips = getClips(ctx)
        lines.forEach {
            clips.add(ClipItem(System.nanoTime().toString(), it, folder, false))
        }
        saveClips(ctx, clips)
    }

    fun isAutoRotate(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_ROTATE, true)

    fun setAutoRotate(ctx: Context, value: Boolean) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ROTATE, value).apply()
    }
}

class SmartKeyboardService : InputMethodService() {

    private lateinit var rootLayout: LinearLayout
    private lateinit var keyboardContainer: LinearLayout
    private lateinit var clipboardContainer: LinearLayout
    private lateinit var folderTabsLayout: LinearLayout
    private lateinit var clipsListLayout: LinearLayout
    private lateinit var btnModeToggle: TextView
    private lateinit var btnRotateToggle: TextView

    private var isClipboardMode = false
    private var activeFolder = "Image Prompts"
    private var layer = 0
    private var shiftState = 0

    private val handler = Handler(Looper.getMainLooper())
    private var deleteRunnable: Runnable? = null

    override fun onCreateInputView(): View {
        val folders = ClipboardRepo.getFolders(this)
        if (folders.isNotEmpty()) activeFolder = folders[0]

        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0F19"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#111827"))
            setPadding(12, 10, 12, 10)
        }

        btnModeToggle = makePillButton("Clips", "#1E293B", "#E2E8F0") {
            isClipboardMode = !isClipboardMode
            updateModeUI()
        }

        val btnFastPaste = makePillButton("Fast Paste", "#6366F1", "#FFFFFF") {
            performFastPaste()
        }

        val btnSaveCopied = makePillButton("+ Save Copy", "#10B981", "#FFFFFF") {
            saveFromSystemClipboard()
        }

        btnRotateToggle = makePillButton(
            if (ClipboardRepo.isAutoRotate(this)) "Rotate: ON" else "Rotate: OFF",
            "#1E293B",
            "#38BDF8"
        ) {
            val next = !ClipboardRepo.isAutoRotate(this)
            ClipboardRepo.setAutoRotate(this, next)
            btnRotateToggle.text = if (next) "Rotate: ON" else "Rotate: OFF"
        }

        topBar.addView(btnModeToggle)
        topBar.addView(spaceView(8))
        topBar.addView(btnFastPaste, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        topBar.addView(spaceView(8))
        topBar.addView(btnSaveCopied)
        topBar.addView(spaceView(8))
        topBar.addView(btnRotateToggle)

        keyboardContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8, 12, 8, 16)
        }

        clipboardContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(250)
            )
        }

        buildClipboardArea()
        buildKeyboardRows()

        rootLayout.addView(topBar)
        rootLayout.addView(keyboardContainer)
        rootLayout.addView(clipboardContainer)

        return rootLayout
    }

    private fun updateModeUI() {
        if (isClipboardMode) {
            keyboardContainer.visibility = View.GONE
            clipboardContainer.visibility = View.VISIBLE
            btnModeToggle.text = "Keys"
            refreshClipboardUI()
        } else {
            clipboardContainer.visibility = View.GONE
            keyboardContainer.visibility = View.VISIBLE
            btnModeToggle.text = "Clips"
        }
    }

    private fun buildClipboardArea() {
        val folderBarRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(10, 8, 10, 8)
        }

        val hScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        folderTabsLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        hScroll.addView(folderTabsLayout)

        val btnNewFolder = makePillButton("+ Folder", "#1E293B", "#A5B4FC") {
            promptNewFolder()
        }

        val btnDeleteAll = makePillButton("Del All", "#7F1D1D", "#FCA5A5") {
            deleteAllInActiveFolder()
        }

        folderBarRow.addView(hScroll)
        folderBarRow.addView(spaceView(6))
        folderBarRow.addView(btnNewFolder)
        folderBarRow.addView(spaceView(6))
        folderBarRow.addView(btnDeleteAll)

        val vScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        clipsListLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 10, 12, 16)
        }
        vScroll.addView(clipsListLayout)

        clipboardContainer.addView(folderBarRow)
        clipboardContainer.addView(vScroll)
    }

    private fun refreshClipboardUI() {
        folderTabsLayout.removeAllViews()
        val folders = ClipboardRepo.getFolders(this)
        if (!folders.contains(activeFolder) && folders.isNotEmpty()) {
            activeFolder = folders[0]
        }

        folders.forEach { folder ->
            val selected = folder == activeFolder
            val tab = makePillButton(
                folder,
                if (selected) "#4F46E5" else "#1E293B",
                if (selected) "#FFFFFF" else "#94A3B8"
            ) {
                activeFolder = folder
                refreshClipboardUI()
            }
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = 8 }
            folderTabsLayout.addView(tab, lp)
        }

        clipsListLayout.removeAllViews()
        val allClips = ClipboardRepo.getClips(this)
        val folderClips = allClips.filter { it.folder == activeFolder }

        if (folderClips.isEmpty()) {
            val empty = TextView(this).apply {
                text = "'$activeFolder' khali hai.\nKoi text copy karke '+ Save Copy' dabayein."
                setTextColor(Color.parseColor("#64748B"))
                gravity = Gravity.CENTER
                setPadding(20, 60, 20, 20)
            }
            clipsListLayout.addView(empty)
            return
        }

        folderClips.forEachIndexed { index, item ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedBg("#1E293B", 12)
                setPadding(16, 14, 12, 14)
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 10 }
                layoutParams = lp
            }

            val badge = TextView(this).apply {
                text = "#${index + 1}"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (index == 0) Color.parseColor("#34D399") else Color.parseColor("#94A3B8"))
                setPadding(0, 0, 12, 0)
            }

            val tvText = TextView(this).apply {
                text = item.text
                textSize = 13f
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    pasteAndRotateClip(item.id)
                }
            }

            val btnDel = TextView(this).apply {
                text = "X"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#F87171"))
                setPadding(18, 8, 12, 8)
                setOnClickListener {
                    val updated = ClipboardRepo.getClips(this@SmartKeyboardService)
                        .filterNot { it.id == item.id }
                    ClipboardRepo.saveClips(this@SmartKeyboardService, updated)
                    refreshClipboardUI()
                }
            }

            card.addView(badge)
            card.addView(tvText)
            card.addView(btnDel)
            clipsListLayout.addView(card)
        }
    }

    private fun performFastPaste() {
        vibrateKey()
        val allClips = ClipboardRepo.getClips(this)
        val firstInFolder = allClips.firstOrNull { it.folder == activeFolder }
        if (firstInFolder == null) {
            Toast.makeText(this, "'$activeFolder' khali hai", Toast.LENGTH_SHORT).show()
            return
        }
        pasteAndRotateClip(firstInFolder.id)
    }

    private fun pasteAndRotateClip(clipId: String) {
        val allClips = ClipboardRepo.getClips(this)
        val idx = allClips.indexOfFirst { it.id == clipId }
        if (idx == -1) return

        val target = allClips[idx]
        currentInputConnection?.commitText(target.text, 1)
        vibrateKey()

        if (ClipboardRepo.isAutoRotate(this)) {
            allClips.removeAt(idx)
            allClips.add(target)
            ClipboardRepo.saveClips(this, allClips)
            if (isClipboardMode) refreshClipboardUI()
        }
    }

    private fun saveFromSystemClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip
        val text = clip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
        if (text.isNullOrEmpty()) {
            Toast.makeText(this, "System clipboard khali hai", Toast.LENGTH_SHORT).show()
            return
        }
        ClipboardRepo.addClip(this, activeFolder, text)
        vibrateKey()
        Toast.makeText(this, "'$activeFolder' mein save ho gaya!", Toast.LENGTH_SHORT).show()
        if (isClipboardMode) refreshClipboardUI()
    }

    private fun deleteAllInActiveFolder() {
        val remaining = ClipboardRepo.getClips(this).filterNot { it.folder == activeFolder }
        ClipboardRepo.saveClips(this, remaining)
        refreshClipboardUI()
        Toast.makeText(this, "'$activeFolder' ke saare items delete ho gaye", Toast.LENGTH_SHORT).show()
    }

    private fun promptNewFolder() {
        val newName = "Folder ${ClipboardRepo.getFolders(this).size + 1}"
        val folders = ClipboardRepo.getFolders(this)
        folders.add(newName)
        ClipboardRepo.saveFolders(this, folders)
        activeFolder = newName
        refreshClipboardUI()
    }

    private fun buildKeyboardRows() {
        keyboardContainer.removeAllViews()

        val rows: List<List<String>> = when (layer) {
            1 -> listOf(
                listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/"),
                listOf("#+=", "*", "\"", "'", ":", ";", "!", "?", "DEL"),
                listOf("ABC", ",", "SPACE", ".", "ENTER")
            )
            2 -> listOf(
                listOf("~", "`", "|", "+", "=", "/", "*", "-", "^", "\\"),
                listOf("$", "#", "@", "%", "&", "_", "(", ")", "{", "}"),
                listOf("123", "[", "]", "<", ">", "!", "?", ":", "DEL"),
                listOf("ABC", ",", "SPACE", ".", "ENTER")
            )
            else -> listOf(
                listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
                listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
                listOf("SHIFT", "z", "x", "c", "v", "b", "n", "m", "DEL"),
                listOf("?123", ",", "SPACE", ".", "ENTER")
            )
        }

        rows.forEachIndexed { rIdx, keys ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(46)
                ).apply { bottomMargin = dp(6) }
                layoutParams = lp
                if (layer == 0 && rIdx == 1) setPadding(dp(14), 0, dp(14), 0)
            }

            keys.forEach { rawKey ->
                val display = when (rawKey) {
                    "SHIFT" -> if (shiftState == 2) "CAPS" else "SHF"
                    "DEL" -> "DEL"
                    "SPACE" -> "SmartFlow"
                    "ENTER" -> "ENT"
                    else -> if (layer == 0 && shiftState > 0 && rawKey.length == 1) rawKey.uppercase() else rawKey
                }

                val isSpecial = rawKey in listOf("SHIFT", "DEL", "?123", "ABC", "#+=", "123", "ENTER")
                val weight = when (rawKey) {
                    "SPACE" -> 4.2f
                    "SHIFT", "DEL", "?123", "ABC", "ENTER" -> 1.45f
                    else -> 1f
                }

                val keyBtn = TextView(this).apply {
                    text = display
                    textSize = if (rawKey == "SPACE" || isSpecial) 12f else 17f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    setTypeface(null, if (isSpecial) Typeface.BOLD else Typeface.NORMAL)
                    background = roundedBg(
                        when {
                            rawKey == "ENTER" -> "#4F46E5"
                            rawKey == "SHIFT" && shiftState > 0 -> "#6366F1"
                            isSpecial -> "#1E293B"
                            else -> "#273244"
                        },
                        8
                    )
                    val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight).apply {
                        leftMargin = dp(2)
                        rightMargin = dp(2)
                    }
                    layoutParams = lp
                }

                if (rawKey == "DEL") {
                    keyBtn.setOnTouchListener { _, event ->
                        when (event.action) {
                            MotionEvent.ACTION_DOWN -> {
                                handleBackspace()
                                deleteRunnable = object : Runnable {
                                    override fun run() {
                                        handleBackspace()
                                        handler.postDelayed(this, 65)
                                    }
                                }
                                handler.postDelayed(deleteRunnable!!, 380)
                                true
                            }
                            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                deleteRunnable?.let { handler.removeCallbacks(it) }
                                true
                            }
                            else -> false
                        }
                    }
                } else {
                    keyBtn.setOnClickListener {
                        handleKeyPress(rawKey, display)
                    }
                }

                rowLayout.addView(keyBtn)
            }
            keyboardContainer.addView(rowLayout)
        }
    }

    private fun handleKeyPress(rawKey: String, outputChar: String) {
        vibrateKey()
        val ic = currentInputConnection ?: return
        when (rawKey) {
            "SHIFT" -> {
                shiftState = (shiftState + 1) % 3
                buildKeyboardRows()
            }
            "?123", "123" -> {
                layer = 1
                buildKeyboardRows()
            }
            "#+=" -> {
                layer = 2
                buildKeyboardRows()
            }
            "ABC" -> {
                layer = 0
                buildKeyboardRows()
            }
            "SPACE" -> ic.commitText(" ", 1)
            "ENTER" -> {
                val options = currentInputEditorInfo?.imeOptions ?: 0
                if ((options and EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0) {
                    ic.performEditorAction(options and EditorInfo.IME_MASK_ACTION)
                } else {
                    ic.commitText("\n", 1)
                }
            }
            else -> {
                ic.commitText(outputChar, 1)
                if (layer == 0 && shiftState == 1) {
                    shiftState = 0
                    buildKeyboardRows()
                }
            }
        }
    }

    private fun handleBackspace() {
        vibrateKey()
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (TextUtils.isEmpty(selected)) {
            ic.deleteSurroundingText(1, 0)
        } else {
            ic.commitText("", 1)
        }
    }

    private fun vibrateKey() {
        val vib = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        vib?.vibrate(VibrationEffect.createOneShot(18, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun makePillButton(label: String, bgHex: String, textHex: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 12f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(textHex))
            background = roundedBg(bgHex, 8)
            setPadding(20, 14, 20, 14)
            setOnClickListener { onClick() }
        }
    }

    private fun roundedBg(hex: String, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(hex))
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    private fun spaceView(widthDp: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(dp(widthDp), 1)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
