package com.damir.budget.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import com.damir.budget.BudgetApp
import com.damir.budget.MainActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

abstract class UiTestBase {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    protected val repo get() = (composeRule.activity.application as BudgetApp).repository
    protected val today: LocalDate get() = LocalDate.now()

    protected fun waitText(text: String, substring: Boolean = false, timeout: Long = 12_000) {
        composeRule.waitUntil(timeout) {
            composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    protected fun waitGone(text: String, timeout: Long = 12_000) {
        composeRule.waitUntil(timeout) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
        }
    }

    protected fun clickText(text: String, substring: Boolean = false) {
        waitText(text, substring)
        composeRule.onAllNodesWithText(text, substring = substring)[0].performClick()
        composeRule.waitForIdle()
    }

    protected fun clickTextScrolled(text: String, substring: Boolean = false) {
        waitText(text, substring)
        composeRule.onAllNodesWithText(text, substring = substring)[0].performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    protected fun clickDescription(desc: String) {
        composeRule.onNodeWithContentDescription(desc).performClick()
        composeRule.waitForIdle()
    }

    protected fun clickBackArrow() {
        composeRule.onNodeWithContentDescription("Назад").performClick()
        composeRule.waitForIdle()
    }

    protected fun pressBack() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    protected fun scrollToText(text: String, substring: Boolean = true) {
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText(text, substring = substring))
        composeRule.waitForIdle()
    }

    protected fun setField(index: Int, value: String) {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size > index
        }
        composeRule.onAllNodes(hasSetTextAction())[index].performTextReplacement(value)
        composeRule.waitForIdle()
    }

    protected fun fieldText(index: Int): String =
        composeRule.onAllNodes(hasSetTextAction())[index].fetchSemanticsNode()
            .config[SemanticsProperties.EditableText].text

    protected fun waitDb(condition: () -> Boolean) {
        composeRule.waitUntil(10_000) { condition() }
    }

    protected fun freeBalance(): Long {
        val ops = runBlocking { repo.operations.first() }
        return ops.sumOf { it.freeDelta }
    }

    protected fun snapshot(name: String) {
        composeRule.waitForIdle()
        val activity = composeRule.activity
        val dir = File("C:/Windows/Temp/opencode/ui-shots").apply { mkdirs() }
        composeRule.runOnUiThread {
            val base = activity.window.decorView
            if (base.width == 0 || base.height == 0) return@runOnUiThread
            val bitmap = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val wmgClass = Class.forName("android.view.WindowManagerGlobal")
            val wmg = wmgClass.getMethod("getInstance").invoke(null)
            @Suppress("UNCHECKED_CAST")
            val windows = wmgClass.getMethod("getWindowViews").invoke(wmg) as List<View>
            val ordered = if (windows.contains(base)) windows.sortedBy { if (it === base) 0 else 1 } else listOf(base) + windows
            ordered.forEach { view ->
                if (view.visibility == View.VISIBLE && view.width > 0 && view.height > 0) {
                    view.draw(canvas)
                }
            }
            FileOutputStream(File(dir, name)).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
    }
}
