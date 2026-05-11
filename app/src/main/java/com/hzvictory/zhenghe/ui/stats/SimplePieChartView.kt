package com.hzvictory.zhenghe.ui.stats

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

class SimplePieChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private val slicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ringBounds = RectF()
    private var entries: List<PieChartEntry> = emptyList()
    private val colors = listOf(
        Color.parseColor("#D1495B"),
        Color.parseColor("#00798C"),
        Color.parseColor("#EDAe49"),
        Color.parseColor("#66A182"),
        Color.parseColor("#2E4057")
    )

    fun submit(entries: List<PieChartEntry>) {
        this.entries = entries
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val desired = (width * 0.58f).toInt().coerceAtLeast(220)
        setMeasuredDimension(width, resolveSize(desired, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (entries.isEmpty()) return
        val total = entries.sumOf { it.value }.coerceAtLeast(1L)
        val size = min(width, height).toFloat()
        val radius = size * 0.36f
        val left = (width / 2f) - radius
        val top = (height / 2f) - radius
        ringBounds.set(left, top, left + radius * 2, top + radius * 2)
        var startAngle = -90f
        entries.forEachIndexed { index, entry ->
            val sweep = (entry.value.toFloat() / total.toFloat()) * 360f
            slicePaint.color = colors[index % colors.size]
            canvas.drawArc(ringBounds, startAngle, sweep, true, slicePaint)
            startAngle += sweep
        }
        slicePaint.color = Color.WHITE
        canvas.drawCircle(width / 2f, height / 2f, radius * 0.52f, slicePaint)
    }
}
