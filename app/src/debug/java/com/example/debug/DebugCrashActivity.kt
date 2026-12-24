package com.example.debug

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.R

/**
 * Debug-only crash viewer Activity using pure Android framework Views.
 *
 * Strictly zero Firebase, zero Ads, zero DataStore, zero Compose, zero AlertDialog, and zero Brush.
 * Displays the scrubbed last crash report with Share and Delete actions (`>= 48dp` touch targets).
 */
class DebugCrashActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val reportText = DebugCrashStore.readLastCrash(this)
            ?: getString(R.string.debug_crash_empty)

        val padOuter = dp(16)
        val padGap = dp(12)
        val minTouch = dp(48)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F5F7FA"))
            setPadding(padOuter, padOuter, padOuter, padOuter)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                setOnApplyWindowInsetsListener { v, insets ->
                    val sys = insets.getInsets(WindowInsets.Type.systemBars())
                    v.setPadding(
                        padOuter + sys.left,
                        padOuter + sys.top,
                        padOuter + sys.right,
                        padOuter + sys.bottom
                    )
                    insets
                }
            } else {
                fitsSystemWindows = true
            }
        }

        val titleView = TextView(this).apply {
            text = getString(R.string.debug_crash_title)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#B3261E"))
        }

        val subtitleView = TextView(this).apply {
            text = getString(R.string.debug_crash_subtitle)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(Color.parseColor("#374151"))
            setPadding(0, dp(6), 0, padGap)
        }

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = padGap
            }
        }

        val shareButton = Button(this).apply {
            tag = TAG_SHARE_BUTTON
            text = getString(R.string.debug_crash_share)
            contentDescription = getString(R.string.debug_crash_share_cd)
            minimumHeight = minTouch
            minHeight = minTouch
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1D4ED8"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                shareCrashReport(reportText)
            }
        }

        val deleteButton = Button(this).apply {
            tag = TAG_DELETE_BUTTON
            text = getString(R.string.debug_crash_delete)
            contentDescription = getString(R.string.debug_crash_delete_cd)
            minimumHeight = minTouch
            minHeight = minTouch
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#B91C1C"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8)
            }
            setOnClickListener {
                DebugCrashStore.clearLastCrash(this@DebugCrashActivity)
                DebugCrashInitProvider.sessionPromptHandled = false
                finish()
            }
        }

        buttonRow.addView(shareButton)
        buttonRow.addView(deleteButton)

        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            setBackgroundColor(Color.WHITE)
        }

        val stackView = TextView(this).apply {
            tag = TAG_STACK_TEXT
            text = reportText
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor("#111827"))
            setTextIsSelectable(true)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

        scrollView.addView(stackView)

        root.addView(titleView)
        root.addView(subtitleView)
        root.addView(buttonRow)
        root.addView(scrollView)

        setContentView(root)
    }

    private fun shareCrashReport(reportText: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, getString(R.string.debug_crash_share_subject))
            putExtra(Intent.EXTRA_TEXT, reportText)
        }
        val chooser = Intent.createChooser(sendIntent, getString(R.string.debug_crash_share_chooser))
        runCatching { startActivity(chooser) }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    companion object {
        const val TAG_SHARE_BUTTON = "debug_crash_share_button"
        const val TAG_DELETE_BUTTON = "debug_crash_delete_button"
        const val TAG_STACK_TEXT = "debug_crash_stack_text"
    }
}
