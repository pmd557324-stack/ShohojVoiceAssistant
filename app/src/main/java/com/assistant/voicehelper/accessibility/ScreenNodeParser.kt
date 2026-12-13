package com.assistant.voicehelper.accessibility

import android.view.accessibility.AccessibilityNodeInfo
import com.assistant.voicehelper.model.ScreenElement

object ScreenNodeParser {
    fun parse(root: AccessibilityNodeInfo?): List<ScreenElement> {
        val result = mutableListOf<ScreenElement>()
        if (root == null) return result
        traverse(root, result)
        return result
    }

    private fun traverse(node: AccessibilityNodeInfo, out: MutableList<ScreenElement>) {
        val text = node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val desc = node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val viewId = node.viewIdResourceName

        if (text != null || desc != null || node.isClickable || node.isEditable) {
            out.add(
                ScreenElement(
                    text = text,
                    contentDescription = desc,
                    viewId = viewId,
                    isClickable = node.isClickable,
                    isEditable = node.isEditable
                )
            )
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            traverse(child, out)
        }
    }
}
