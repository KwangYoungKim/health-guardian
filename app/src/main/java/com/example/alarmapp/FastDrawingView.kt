package com.example.alarmapp

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View

class FastDrawingView(context: Context) : View(context) {
    private var mBitmap: Bitmap? = null
    private var mCanvas: Canvas? = null
    private val mPath = Path()
    private val mBitmapPaint = Paint(Paint.DITHER_FLAG)
    private var mPaint = Paint().apply {
        isAntiAlias = true
        isDither = true
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 12f
    }
    
    // Store paths for bounds calculation (cropping later)
    private val allPaths = mutableListOf<Path>()
    private val allPaints = mutableListOf<Paint>()

    fun setDrawColor(color: Int) {
        mPaint = Paint(mPaint).apply { this.color = color }
    }
    
    fun setStrokeWidth(width: Float) {
        mPaint = Paint(mPaint).apply { this.strokeWidth = width }
    }
    
    fun clear() {
        mBitmap?.eraseColor(Color.TRANSPARENT)
        allPaths.clear()
        allPaints.clear()
        invalidate()
    }
    
    fun hasDrawing(): Boolean {
        return allPaths.isNotEmpty()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            val newBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            mCanvas = Canvas(newBitmap)
            if (mBitmap != null) {
                mCanvas?.drawBitmap(mBitmap!!, 0f, 0f, null)
                mBitmap?.recycle()
            }
            mBitmap = newBitmap
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        mBitmap?.let { canvas.drawBitmap(it, 0f, 0f, mBitmapPaint) }
        canvas.drawPath(mPath, mPaint)
    }

    private var mX = 0f
    private var mY = 0f
    private val TOUCH_TOLERANCE = 4f

    private fun touchStart(x: Float, y: Float) {
        mPath.reset()
        mPath.moveTo(x, y)
        mX = x
        mY = y
    }

    private fun touchMove(x: Float, y: Float) {
        val dx = Math.abs(x - mX)
        val dy = Math.abs(y - mY)
        if (dx >= TOUCH_TOLERANCE || dy >= TOUCH_TOLERANCE) {
            mPath.quadTo(mX, mY, (x + mX) / 2, (y + mY) / 2)
            mX = x
            mY = y
        }
    }

    private fun touchUp() {
        mPath.lineTo(mX, mY)
        mCanvas?.drawPath(mPath, mPaint)
        
        // Save path and paint for bounds extraction
        allPaths.add(Path(mPath))
        allPaints.add(Paint(mPaint))
        
        mPath.reset()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                touchStart(x, y)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                touchMove(x, y)
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                touchUp()
                invalidate()
            }
        }
        return true
    }

    fun getCroppedBitmap(): Bitmap? {
        if (allPaths.isEmpty()) return null
        val bounds = RectF()
        val combinedPath = Path()
        for (p in allPaths) {
            combinedPath.addPath(p)
        }
        combinedPath.computeBounds(bounds, true)
        
        if (bounds.width() == 0f && bounds.height() == 0f) return null
        
        val padding = 60f
        val outWidth = (bounds.width() + padding * 2).toInt().coerceAtLeast(100)
        val outHeight = (bounds.height() + padding * 2).toInt().coerceAtLeast(100)
        
        val cropped = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(cropped)
        canvas.translate(-bounds.left + padding, -bounds.top + padding)
        
        for (i in allPaths.indices) {
            canvas.drawPath(allPaths[i], allPaints[i])
        }
        return cropped
    }
}
