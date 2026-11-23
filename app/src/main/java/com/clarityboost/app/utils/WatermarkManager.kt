package com.clarityboost.app.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WatermarkManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun addWatermark(inputBitmap: Bitmap): Bitmap {
        val result = inputBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)
        
        val paintText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#80FFFFFF") // Semi-transparent white
            textSize = (result.width * 0.03f).coerceAtLeast(20f)
            textAlign = Paint.Align.RIGHT
            setShadowLayer(5f, 0f, 0f, Color.BLACK)
        }

        val paintLogo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#80000000") // Semi-transparent black for faux logo box
        }
        
        val text = "Enhanced with ClarityBoost"
        val margin = 20f
        
        val x = result.width.toFloat() - margin
        val y = result.height.toFloat() - margin
        
        // Draw faux logo background
        val textWidth = paintText.measureText(text)
        canvas.drawRect(
            x - textWidth - 10f, 
            y - paintText.textSize, 
            x + 10f, 
            y + 10f, 
            paintLogo
        )
        
        // Draw text
        canvas.drawText(text, x, y, paintText)
        
        return result
    }
}
