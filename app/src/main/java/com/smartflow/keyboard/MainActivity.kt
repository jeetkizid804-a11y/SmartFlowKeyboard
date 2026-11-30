package com.smartflow.keyboard

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0B0F19"))
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 60, 40, 60)
        }

        val title = TextView(this).apply {
            text = "SmartFlow Keyboard"
            textSize = 24f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
        }

        val subtitle = TextView(this).apply {
            text = "Chrome, YouTube aur har app mein Fast-Paste & Folder Clipboard chalane ke liye neeche diye gaye 2 steps mukammal karein:"
            textSize = 14f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 12, 0, 32)
        }

        val btnEnable = Button(this).apply {
            text = "1. Enable SmartFlow Keyboard"
            setBackgroundColor(Color.parseColor("#6366F1"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }
        }

        val btnSelect = Button(this).apply {
            text = "2. Select as Default Keyboard"
            setBackgroundColor(Color.parseColor("#10B981"))
            setTextColor(Color.WHITE)
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 20 }
            layoutParams = params
            setOnClickListener {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            }
        }

        val divider = TextView(this).apply {
            text = "\nBulk Import Prompts / Scripts"
            textSize = 18f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 36, 0, 12)
        }

        val folderInput = EditText(this).apply {
            hint = "Folder Name (e.g., Image Prompts, Scripts)"
            setText("Image Prompts")
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setBackgroundColor(Color.parseColor("#1E293B"))
            setPadding(24, 24, 24, 24)
        }

        val bulkInput = EditText(this).apply {
            hint = "Har line ek alag clip ban jayegi..."
            minLines = 5
            gravity = Gravity.TOP
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setBackgroundColor(Color.parseColor("#1E293B"))
            setPadding(24, 24, 24, 24)
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 16 }
            layoutParams = params
        }

        val btnImport = Button(this).apply {
            text = "+ Save Lines to Folder"
            setBackgroundColor(Color.parseColor("#3B82F6"))
            setTextColor(Color.WHITE)
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 20 }
            layoutParams = params
            setOnClickListener {
                val fName = folderInput.text.toString().trim().ifEmpty { "General" }
                val lines = bulkInput.text.toString().split("\n")
                    .map { it.trim() }.filter { it.isNotEmpty() }
                if (lines.isEmpty()) {
                    Toast.makeText(this@MainActivity, "Pehle kuch text likhein", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                ClipboardRepo.bulkAdd(this@MainActivity, fName, lines)
                bulkInput.setText("")
                Toast.makeText(this@MainActivity, "${lines.size} items '$fName' mein save ho gaye!", Toast.LENGTH_SHORT).show()
            }
        }

        container.addView(title)
        container.addView(subtitle)
        container.addView(btnEnable)
        container.addView(btnSelect)
        container.addView(divider)
        container.addView(folderInput)
        container.addView(bulkInput)
        container.addView(btnImport)
        root.addView(container)
        setContentView(root)
    }
}
