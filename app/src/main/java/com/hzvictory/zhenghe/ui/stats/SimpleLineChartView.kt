package com.hzvictory.zhenghe.ui.stats

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

class SimpleLineChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
        color = Color.parseColor("#D1495B")
    }
    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#D1495B")
    }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.parseColor("#B0BEC5")
    }
    private val path = Path()
    private var entries: List<LineChartEntry> = emptyList()

    fun submit(entries: List<LineChartEntry>) {
        this.entries = entries
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), resolveSize(220, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (entries.size < 2) return
        val max = entries.maxOf { it.value }.coerceAtLeast(1L).toFloat()
        val chartLeft = paddingLeft + 16f
        val chartBottom = height - paddingBottom - 16f
        val chartTop = paddingTop + 16f
        val chartWidth = width - chartLeft - paddingRight - 16f
        val chartHeight = chartBottom - chartTop
        canvas.drawLine(chartLeft, chartBottom, chartLeft + chartWidth, chartBottom, axisPaint)
        path.reset()
        entries.forEachIndexed { index, entry ->
            val x = chartLeft + (chartWidth / (entries.size - 1).coerceAtLeast(1)) * index
            val y = chartBottom - ((entry.value / max) * chartHeight)
            if (index == 0) {
                path.moveTo(x, y)
            } else {
                path.lineTo(x, y)
            }
            canvas.drawCircle(x, y, 7f, pointPaint)
        }
        canvas.drawPath(path, linePaint)
    }
}
