package com.assistant.voicehelper.accessibility

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.assistant.voicehelper.model.ScreenElement

object ScreenNodeParser {

    private const val MAX_TREE_DEPTH = 18

    fun extractVisibleElements(root: AccessibilityNodeInfo): List<ScreenElement> {
        val collected = mutableListOf<ScreenElement>()
        traverse(node = root, depth = 0, out = collected)
        return collected
    }

    private fun traverse(
        node: AccessibilityNodeInfo?,
        depth: Int,
        out: MutableList<ScreenElement>
    ) {
        if (node == null || depth > MAX_TREE_DEPTH || !node.isVisibleToUser) return

        val text = node.text?.toString()?.trim().orEmpty()
        val contentDesc = node.contentDescription?.toString()?.trim().orEmpty()
        val clickable = node.isClickable

        if (text.isNotEmpty() || contentDesc.isNotEmpty() || clickable) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            out.add(
                ScreenElement(
                    text = text,
                    contentDescription = contentDesc,
                    className = node.className?.toString()?.substringAfterLast('.') ?: "View",
                    viewId = node.viewIdResourceName.orEmpty(),
                    isClickable = clickable,
                    boundsLabel = "[${rect.left},${rect.top},${rect.right},${rect.bottom}]"
                )
            )
        }

        for (i in 0 until node.childCount) {
            traverse(node.getChild(i), depth + 1, out)
        }
    }

    fun findClickableNodeByQuery(
        root: AccessibilityNodeInfo,
        query: String
    ): AccessibilityNodeInfo? {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return null
        return searchNode(root, normalized, depth = 0)
    }

    private fun searchNode(
        node: AccessibilityNodeInfo?,
        query: String,
        depth: Int
    ): AccessibilityNodeInfo? {
        if (node == null || depth > MAX_TREE_DEPTH || !node.isVisibleToUser) return null

        val text = node.text?.toString()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()

        if (text.contains(query) || desc.contains(query)) {
            val clickableAncestor = findNearestClickableAncestor(node)
            if (clickableAncestor != null) return clickableAncestor
        }

        for (i in 0 until node.childCount) {
            val found = searchNode(node.getChild(i), query, depth + 1)
            if (found != null) return found
        }
        return null
    }

    private fun findNearestClickableAncestor(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var hops = 0
        while (current != null && hops < 5) {
            if (current.isClickable && current.isEnabled) {
                return current
            }
            current = current.parent
            hops++
        }
        return null
    }

    fun formatReadableSummary(elements: List<ScreenElement>): String {
        val uniqueLines = elements
            .mapNotNull { el ->
                when {
                    el.text.isNotEmpty() -> el.text
                    el.contentDescription.isNotEmpty() -> el.contentDescription
                    else -> null
                }
            }
            .distinct()
            .take(15)

        return uniqueLines.joinToString(separator = "। ")
    }
}
