package com.damir.budget.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.damir.budget.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class UiSmokeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun snapshot(name: String) {
        composeRule.waitForIdle()
        val activity = composeRule.activity
        composeRule.runOnUiThread {
            val view = activity.window.decorView
            if (view.width == 0 || view.height == 0) {
                println("UI-SHOT: view not laid out ${view.width}x${view.height}")
                return@runOnUiThread
            }
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            view.draw(canvas)
            val dir = File("C:/Windows/Temp/opencode/ui-shots").apply { mkdirs() }
            val file = File(dir, name)
            FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
            println("UI-SHOT: ${bitmap.width}x${bitmap.height} -> ${file.absolutePath}")
        }
    }

    @Test
    fun overviewOpensAndRenders() {
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithText("Свободно сейчас").fetchSemanticsNodes().isNotEmpty()
        }
        snapshot("overview-initial.png")
    }
}
