package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "FlowMicAccessibility"

/**
 * Lightweight Accessibility bridge that auto-inserts dictated text directly into whichever
 * text input box is focused above Gboard across any app, preserving existing text at cursor.
 */
class FlowMicAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        private var instance: FlowMicAccessibilityService? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun insertTextIntoActiveField(context: Context, text: String): Boolean {
            val service = instance ?: return false
            return service.performInsert(context, text)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
        Log.d(TAG, "FlowMic Accessibility bridge connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Lightweight passive listener; we only query focused input node on explicit dictation completion.
    }

    override fun onInterrupt() {
        Log.w(TAG, "FlowMic Accessibility bridge interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
    }

    private fun performInsert(context: Context, textToInsert: String): Boolean {
        if (textToInsert.isBlank()) return false

        val targetNode = findFocusedEditableNode() ?: return false
        return try {
            val existingText = targetNode.text?.toString().orEmpty()
            val hintText = targetNode.hintText?.toString().orEmpty()
            val isShowingHintOnly = existingText.isNotEmpty() && existingText == hintText
            val baseText = if (isShowingHintOnly) "" else existingText

            val selStart = targetNode.textSelectionStart
            val selEnd = targetNode.textSelectionEnd

            val newText = if (selStart in 0..baseText.length && selEnd in selStart..baseText.length) {
                val prefix = baseText.substring(0, selStart)
                val suffix = baseText.substring(selEnd)
                val spacer = if (prefix.isNotEmpty() && !prefix.endsWith(" ") && !prefix.endsWith("\n")) " " else ""
                prefix + spacer + textToInsert + suffix
            } else if (baseText.isBlank()) {
                textToInsert
            } else {
                val spacer = if (baseText.endsWith(" ") || baseText.endsWith("\n")) "" else " "
                baseText + spacer + textToInsert
            }

            val setArgs = Bundle().apply {
                putCharSequence(
                    AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                    newText,
                )
            }
            val setOk = targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, setArgs)
            if (setOk) {
                val cursorPos = newText.length
                val selArgs = Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursorPos)
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursorPos)
                }
                targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selArgs)
                true
            } else {
                // Fallback: copy to clipboard and dispatch ACTION_PASTE into the focused field
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("FlowMic Dictation", textToInsert))
                targetNode.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to insert text via AccessibilityNodeInfo", e)
            false
        }
    }

    private fun findFocusedEditableNode(): AccessibilityNodeInfo? {
        rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let { node ->
            if (node.isEditable && node.packageName?.toString() != packageName) {
                return node
            }
        }
        // Scan interactive windows (essential when Gboard or an overlay is open)
        val interactiveWindows = runCatching { windows }.getOrNull().orEmpty()
        for (window in interactiveWindows) {
            val root = window.root ?: continue
            if (root.packageName?.toString() == packageName) continue
            val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (focused != null && focused.isEditable) {
                return focused
            }
        }
        // Fallback: allow inserting into our own app's ephemeral test input if focused
        return rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?.takeIf { it.isEditable }
    }
}
