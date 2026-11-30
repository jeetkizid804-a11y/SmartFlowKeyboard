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
    var pinned: Boolean = false,
    var used: Boolean = false
)

object ClipboardRepo {
    private const val PREF = "smartflow_clips_pref"
    private const val KEY_FOLDERS = "folders_json"
    private const val KEY_CLIPS = "clips_json"
    private const val KEY_ROTATE = "auto_rotate"
    private const val KEY_AUTO_COPY = "auto_copy"
    private const val KEY_SUGGESTIONS = "suggestions_enabled"
    private const val KEY_LAST_COPIED = "last_auto_copied"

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
        if (list.isEmpty()) {
            list.add("General")
            saveFolders(ctx, list)
        }
        return list
    }

    fun saveFolders(ctx: Context, folders: List<String>) {
        val arr = JSONArray()
        folders.forEach { arr.put(it) }
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putString(KEY_FOLDERS, arr.toString()).apply()
    }

    fun renameFolder(ctx: Context, oldName: String, newName: String): Boolean {
        val clean = newName.trim()
        if (clean.isEmpty() || clean == oldName) return false
        val folders = getFolders(ctx)
        val idx = folders.indexOf(oldName)
        if (idx == -1) return false

        if (folders.contains(clean)) {
            folders.removeAt(idx)
        } else {
            folders[idx] = clean
        }
        saveFolders(ctx, folders)

        val clips = getClips(ctx)
        clips.forEach { if (it.folder == oldName) it.folder = clean }
        saveClips(ctx, clips)
        return true
    }

    fun deleteFolder(ctx: Context, folderName: String): String {
        val folders = getFolders(ctx)
        folders.remove(folderName)
        if (folders.isEmpty()) folders.add("General")
        saveFolders(ctx, folders)

        val clips = getClips(ctx).filterNot { it.folder == folderName }
        saveClips(ctx, clips)
        return folders.first()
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
                    pinned = o.optBoolean("pinned", false),
                    used = o.optBoolean("used", false)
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
                put("used", it.used)
            }
            arr.put(o)
        }
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putString(KEY_CLIPS, arr.toString()).apply()
    }

    fun addClip(ctx: Context, folder: String, text: String, avoidDuplicateTop: Boolean = false): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val folders = getFolders(ctx)
        if (!folders.contains(folder)) {
            folders.add(folder)
            saveFolders(ctx, folders)
        }
        val clips = getClips(ctx)
        if (avoidDuplicateTop) {
            val lastSameFolder = clips.lastOrNull { it.folder == folder }
            if (lastSameFolder != null && lastSameFolder.text == clean) return false
        }
        clips.add(ClipItem(System.nanoTime().toString(), clean, folder, pinned = false, used = false))
        saveClips(ctx, clips)
        return true
    }

    fun isAutoRotate(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_ROTATE, true)

    fun setAutoRotate(ctx: Context, value: Boolean) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ROTATE, value).apply()
    }

    fun isAutoCopy(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_COPY, true)

    fun setAutoCopy(ctx: Context, value: Boolean) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTO_COPY, value).apply()
    }

    fun isSuggestionsEnabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_SUGGESTIONS, true)

    fun setSuggestionsEnabled(ctx: Context, value: Boolean) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SUGGESTIONS, value).apply()
    }

    fun getLastAutoCopied(ctx: Context): String? =
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_LAST_COPIED, null)

    fun setLastAutoCopied(ctx: Context, value: String) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putString(KEY_LAST_COPIED, value).apply()
    }
}

class SmartKeyboardService : InputMethodService() {

    private val colBgMain = "#1D1B16"
    private val colBgBar = "#24211A"
    private val colKeyNormal = "#363227"
    private val colKeyPress = "#4A4537"
    private val colKeySpecial = "#2D2A21"
    private val colAccent = "#556B47"
    private val colAccentBright = "#6C875A"
    private val colTextCream = "#ECE6D8"
    private val colTextSub = "#B5AC99"
    private val colUsedTag = "#9CA88E"

    private lateinit var rootLayout: LinearLayout
    private lateinit var suggestionBar: LinearLayout
    private lateinit var keyboardContainer: LinearLayout
    private lateinit var clipboardContainer: LinearLayout
    private lateinit var folderTabsLayout: LinearLayout
    private lateinit var clipsListLayout: LinearLayout

    private lateinit var btnModeToggle: TextView
    private lateinit var btnRotateToggle: TextView
    private lateinit var btnAutoCopyToggle: TextView
    private lateinit var btnSuggestToggle: TextView

    private var isClipboardMode = false
    private var activeFolder = "Image Prompts"
    private var layer = 0
    private var shiftState = 0
    private var renameStep = 0

    private val handler = Handler(Looper.getMainLooper())
    private var deleteRunnable: Runnable? = null
    private var clipboardManager: ClipboardManager? = null

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (!ClipboardRepo.isAutoCopy(this)) return@OnPrimaryClipChangedListener
        val text = getSystemClipText() ?: return@OnPrimaryClipChangedListener
        if (text == ClipboardRepo.getLastAutoCopied(this)) return@OnPrimaryClipChangedListener
        ClipboardRepo.setLastAutoCopied(this, text)
        val added = ClipboardRepo.addClip(this, activeFolder, text, avoidDuplicateTop = true)
        if (added) {
            Toast.makeText(this, "Auto-copied → $activeFolder", Toast.LENGTH_SHORT).show()
            if (isClipboardMode) refreshClipboardUI()
        }
    }

    private val commonWords = listOf(
        "the", "and", "for", "with", "this", "that", "from", "have", "are", "you",
        "your", "prompt", "scene", "cinematic", "lighting", "ultra", "realistic",
        "camera", "angle", "detail", "script", "video", "hook", "story", "create",
        "generate", "style", "dark", "moody", "focus", "high", "quality", "image"
    )

    override fun onCreate() {
        super.onCreate()
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboardManager?.addPrimaryClipChangedListener(clipListener)
    }

    override fun onDestroy() {
        clipboardManager?.removePrimaryClipChangedListener(clipListener)
        super.onDestroy()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        updateSuggestionsBar()
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        updateSuggestionsBar()
    }

    override fun onCreateInputView(): View {
        val folders = ClipboardRepo.getFolders(this)
        activeFolder = folders.first()

        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor(colBgMain))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor(colBgBar))
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }

        btnModeToggle = makePillButton("Clips", colKeySpecial, colTextCream) {
            isClipboardMode = !isClipboardMode
            updateModeUI()
        }

        val btnFastPaste = makePillButton("⚡ Fast Paste", colAccent, colTextCream) {
            performFastPaste()
        }

        val btnSaveCopy = makePillButton("+ Save", colKeyNormal, colTextCream) {
            saveFromSystemClipboard()
        }

        btnAutoCopyToggle = makePillButton(
            if (ClipboardRepo.isAutoCopy(this)) "AutoC: ON" else "AutoC: OFF",
            colKeySpecial,
            colUsedTag
        ) {
            val next = !ClipboardRepo.isAutoCopy(this)
            ClipboardRepo.setAutoCopy(this, next)
            btnAutoCopyToggle.text = if (next) "AutoC: ON" else "AutoC: OFF"
        }

        btnRotateToggle = makePillButton(
            if (ClipboardRepo.isAutoRotate(this)) "Rot: ON" else "Rot: OFF",
            colKeySpecial,
            colTextSub
        ) {
            val next = !ClipboardRepo.isAutoRotate(this)
            ClipboardRepo.setAutoRotate(this, next)
            btnRotateToggle.text = if (next) "Rot: ON" else "Rot: OFF"
        }

        btnSuggestToggle = makePillButton(
            if (ClipboardRepo.isSuggestionsEnabled(this)) "Sug: ON" else "Sug: OFF",
            colKeySpecial,
            colTextSub
        ) {
            val next = !ClipboardRepo.isSuggestionsEnabled(this)
            ClipboardRepo.setSuggestionsEnabled(this, next)
            btnSuggestToggle.text = if (next) "Sug: ON" else "Sug: OFF"
            updateSuggestionsBar()
        }

        val topScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val extraRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        extraRow.addView(btnSaveCopy)
        extraRow.addView(spaceView(6))
        extraRow.addView(btnAutoCopyToggle)
        extraRow.addView(spaceView(6))
        extraRow.addView(btnRotateToggle)
        extraRow.addView(spaceView(6))
        extraRow.addView(btnSuggestToggle)
        topScroll.addView(extraRow)

        topBar.addView(btnModeToggle)
        topBar.addView(spaceView(6))
        topBar.addView(btnFastPaste)
        topBar.addView(spaceView(6))
        topBar.addView(topScroll)

        suggestionBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor(colBgMain))
            setPadding(dp(8), dp(4), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(38)
            )
        }

        keyboardContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(12))
        }

        clipboardContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(255)
            )
        }

        buildClipboardArea()
        buildKeyboardRows()
        updateSuggestionsBar()

        rootLayout.addView(topBar)
        rootLayout.addView(suggestionBar)
        rootLayout.addView(keyboardContainer)
        rootLayout.addView(clipboardContainer)

        return rootLayout
    }

    private fun updateModeUI() {
        if (isClipboardMode) {
            keyboardContainer.visibility = View.GONE
            suggestionBar.visibility = View.GONE
            clipboardContainer.visibility = View.VISIBLE
            btnModeToggle.text = "Keys"
            refreshClipboardUI()
        } else {
            clipboardContainer.visibility = View.GONE
            keyboardContainer.visibility = View.VISIBLE
            btnModeToggle.text = "Clips"
            updateSuggestionsBar()
        }
    }

    private fun updateSuggestionsBar() {
        suggestionBar.removeAllViews()
        if (isClipboardMode || !ClipboardRepo.isSuggestionsEnabled(this)) {
            suggestionBar.visibility = View.GONE
            return
        }
        suggestionBar.visibility = View.VISIBLE

        val before = currentInputConnection?.getTextBeforeCursor(40, 0)?.toString() ?: ""
        val currentToken = before.takeLastWhile { it.isLetterOrDigit() || it == '_' }

        val dynamicPool = mutableListOf<String>()
        ClipboardRepo.getClips(this).take(30).forEach { clip ->
            clip.text.split(Regex("\\s+")).forEach { raw ->
                val cleaned = raw.trim { !it.isLetterOrDigit() }
                if (cleaned.length >= 2) dynamicPool.add(cleaned)
            }
        }
        dynamicPool.addAll(commonWords)

        val candidates = if (currentToken.isNotEmpty()) {
            val lower = currentToken.lowercase()
            val prefixMatches = dynamicPool.filter {
                it.lowercase().startsWith(lower) && it.lowercase() != lower
            }
            val baseList = if (prefixMatches.isNotEmpty()) prefixMatches else listOf(currentToken)
            baseList.distinctBy { it.lowercase() }.take(3)
        } else {
            listOf("prompt", "script", "scene").distinctBy { it.lowercase() }
        }

        candidates.forEachIndexed { idx, word ->
            val tv = TextView(this).apply {
                text = word
                textSize = 13f
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(Color.parseColor(if (idx == 0) colTextCream else colTextSub))
                background = roundedBg(if (idx == 0) colKeyNormal else colKeySpecial, 8)
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    1f
                ).apply {
                    if (idx > 0) leftMargin = dp(6)
                }
                setOnClickListener {
                    applySuggestion(word, currentToken.length)
                }
            }
            suggestionBar.addView(tv)
        }
    }

    private fun applySuggestion(word: String, replaceLength: Int) {
        vibrateKey()
        val ic = currentInputConnection ?: return
        if (replaceLength > 0) {
            ic.deleteSurroundingText(replaceLength, 0)
        }
        ic.commitText("$word ", 1)
        updateSuggestionsBar()
    }

    private fun buildClipboardArea() {
        val folderBarRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor(colBgBar))
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }

        val hScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        folderTabsLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        hScroll.addView(folderTabsLayout)

        val btnNewFolder = makePillButton("+ Folder", colKeyNormal, colTextCream) {
            val folders = ClipboardRepo.getFolders(this)
            val newName = "Folder ${folders.size + 1}"
            folders.add(newName)
            ClipboardRepo.saveFolders(this, folders)
            activeFolder = newName
            renameStep = 0
            refreshClipboardUI()
        }

        val btnRenameFolder = makePillButton("Rename", colKeySpecial, colUsedTag) {
            renameStep = (renameStep + 1) % 3
            val suffix = when (renameStep) {
                1 -> " Prompts"
                2 -> " Scripts"
                else -> " Ready"
            }
            val newName = activeFolder.replace(Regex(" (Prompts|Scripts|Ready)$"), "") + suffix
            if (ClipboardRepo.renameFolder(this, activeFolder, newName)) {
                activeFolder = newName
                Toast.makeText(this, "Renamed → $activeFolder", Toast.LENGTH_SHORT).show()
                refreshClipboardUI()
            }
        }

        val btnDeleteFolder = makePillButton("Del Folder", "#4A2522", "#F2B8B5") {
            val old = activeFolder
            activeFolder = ClipboardRepo.deleteFolder(this, old)
            Toast.makeText(this, "Deleted '$old'", Toast.LENGTH_SHORT).show()
            refreshClipboardUI()
        }

        val btnClearClips = makePillButton("Clear", "#4A2522", "#F2B8B5") {
            val remaining = ClipboardRepo.getClips(this).filterNot { it.folder == activeFolder }
            ClipboardRepo.saveClips(this, remaining)
            Toast.makeText(this, "Cleared '$activeFolder'", Toast.LENGTH_SHORT).show()
            refreshClipboardUI()
        }

        folderBarRow.addView(hScroll)
        folderBarRow.addView(spaceView(6))
        folderBarRow.addView(btnNewFolder)
        folderBarRow.addView(spaceView(6))
        folderBarRow.addView(btnRenameFolder)
        folderBarRow.addView(spaceView(6))
        folderBarRow.addView(btnDeleteFolder)
        folderBarRow.addView(spaceView(6))
        folderBarRow.addView(btnClearClips)

        val vScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MAT
