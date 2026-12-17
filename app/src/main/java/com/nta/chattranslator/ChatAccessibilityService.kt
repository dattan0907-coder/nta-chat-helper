package com.nta.chattranslator

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ChatAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: ChatAccessibilityService? = null
            private set

        fun isRunning(): Boolean = instance != null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Lightweight: no heavy processing on events
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
        }
    }

    fun getCurrentEditableText(): String? {
        val node = findActiveEditableNode() ?: return null
        val text = node.text?.toString()?.trim()
        return if (text.isNullOrEmpty()) null else text
    }

    fun replaceCurrentEditableText(newText: String): Boolean {
        val node = findActiveEditableNode() ?: return false
        val args = Bundle().apply {
            putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                newText
            )
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findActiveEditableNode(): AccessibilityNodeInfo? {
        val myPkg = packageName

        val root = rootInActiveWindow
        if (root != null && root.packageName?.toString() != myPkg) {
            val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (focused != null && focused.isEditable && focused.packageName?.toString() != myPkg) {
                return focused
            }
        }

        val allWindows = windows ?: return null
        for (window in allWindows) {
            val winRoot = window.root ?: continue
            if (winRoot.packageName?.toString() == myPkg) continue

            val focused = winRoot.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (focused != null && focused.isEditable) {
                return focused
            }
            val found = findFirstEditable(winRoot)
            if (found != null) return found
        }
        return null
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable && node.isVisibleToUser) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val res = findFirstEditable(child)
            if (res != null) return res
        }
        return null
    }
}
