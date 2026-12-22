package com.example.ui.security

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.annotation.ColorInt
import kotlin.math.hypot
import kotlin.math.min

/**
 * Pure geometric helpers for 3x3 Android pattern lock hit-testing and segment traversal.
 * All coordinates are in the PatternLockView's local pixel coordinate space.
 */
object PatternGeometry {

  data class GridMetrics(
    val left: Float,
    val top: Float,
    val size: Float,
  ) {
    val cellSize: Float
      get() = if (size > 0f) size / 3f else 0f

    val hitRadius: Float
      get() = cellSize * 0.34f

    fun centerX(index: Int): Float {
      val col = index % 3
      return left + col * cellSize + cellSize / 2f
    }

    fun centerY(index: Int): Float {
      val row = index / 3
      return top + row * cellSize + cellSize / 2f
    }

    fun isInsideGrid(x: Float, y: Float): Boolean =
      size > 0f && x >= left && x <= left + size && y >= top && y <= top + size
  }

  fun computeGridMetrics(
    width: Int,
    height: Int,
    paddingLeft: Int = 0,
    paddingTop: Int = 0,
    paddingRight: Int = 0,
    paddingBottom: Int = 0,
  ): GridMetrics {
    val availableW = (width - paddingLeft - paddingRight).coerceAtLeast(0).toFloat()
    val availableH = (height - paddingTop - paddingBottom).coerceAtLeast(0).toFloat()
    val size = min(availableW, availableH)
    val left = paddingLeft + (availableW - size) / 2f
    val top = paddingTop + (availableH - size) / 2f
    return GridMetrics(left = left, top = top, size = size)
  }

  /**
   * Finds the single dot directly under ([x], [y]), or null if outside all hit circles.
   */
  fun hitTestDot(x: Float, y: Float, metrics: GridMetrics): Int? {
    val radius = metrics.hitRadius
    if (radius <= 0f) return null
    var closestIdx: Int? = null
    var closestDist = Float.MAX_VALUE
    for (idx in 0 until 9) {
      val dist = hypot(x - metrics.centerX(idx), y - metrics.centerY(idx))
      if (dist <= radius && dist < closestDist) {
        closestDist = dist
        closestIdx = idx
      }
    }
    return closestIdx
  }

  /**
   * Returns all unselected dots intersected by the line segment ([startX], [startY]) -> ([endX], [endY]),
   * ordered by projection parameter `t` along the segment so fast finger sweeps preserve traversal order.
   */
  fun findCrossedDotsAlongSegment(
    startX: Float,
    startY: Float,
    endX: Float,
    endY: Float,
    metrics: GridMetrics,
    alreadySelected: Set<Int>,
  ): List<Int> {
    val radius = metrics.hitRadius
    if (radius <= 0f) return emptyList()

    val dx = endX - startX
    val dy = endY - startY
    val lenSq = dx * dx + dy * dy

    if (lenSq <= 1e-4f) {
      val single = hitTestDot(endX, endY, metrics)
      return if (single != null && single !in alreadySelected) listOf(single) else emptyList()
    }

    val hits = mutableListOf<Pair<Int, Float>>()
    for (idx in 0 until 9) {
      if (idx in alreadySelected) continue
      val cx = metrics.centerX(idx)
      val cy = metrics.centerY(idx)
      val t = (((cx - startX) * dx + (cy - startY) * dy) / lenSq).coerceIn(0f, 1f)
      val closestX = startX + t * dx
      val closestY = startY + t * dy
      val dist = hypot(cx - closestX, cy - closestY)
      if (dist <= radius) {
        hits.add(idx to t)
      }
    }
    if (hits.size <= 1) {
      return hits.map { it.first }
    }
    return hits.sortedWith(compareBy<Pair<Int, Float>> { it.second }.thenBy { it.first }).map {
      it.first
    }
  }

  /**
   * Standard Android 3x3 pattern-lock midpoint rule: if connecting [fromDot] -> [toDot]
   * passes directly over a center grid dot, returns that intermediate dot index.
   */
  fun resolveCollinearIntermediateDot(fromDot: Int, toDot: Int): Int? {
    if (fromDot !in 0..8 || toDot !in 0..8 || fromDot == toDot) return null
    val r1 = fromDot / 3
    val c1 = fromDot % 3
    val r2 = toDot / 3
    val c2 = toDot % 3
    val sumR = r1 + r2
    val sumC = c1 + c2
    if (sumR % 2 == 0 && sumC % 2 == 0) {
      val mid = (sumR / 2) * 3 + (sumC / 2)
      if (mid != fromDot && mid != toDot) {
        return mid
      }
    }
    return null
  }
}

/**
 * Native Android custom View implementing continuous single-finger drag tracking
 * over a 3x3 pattern lock grid using MotionEvent coordinates and segment-to-circle intersection.
 */
class PatternLockView @JvmOverloads constructor(
  context: Context,
  attrs: AttributeSet? = null,
  defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

  private val selectedNodes = mutableListOf<Int>()
  private val selectedSet = hashSetOf<Int>()

  private var metrics = PatternGeometry.GridMetrics(0f, 0f, 0f)
  private var activePointerId = MotionEvent.INVALID_POINTER_ID
  private var lastTouchX = 0f
  private var lastTouchY = 0f
  private var activeDragPoint: PointF? = null
  private var isEnabledForInput = true

  var onNodesChangedListener: ((List<Int>) -> Unit)? = null
  var onPatternCompletedListener: ((List<Int>) -> Unit)? = null
  var onPatternCancelledListener: (() -> Unit)? = null

  private val linePaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeCap = Paint.Cap.ROUND
      strokeJoin = Paint.Join.ROUND
    }

  private val trailingLinePaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeCap = Paint.Cap.ROUND
      strokeJoin = Paint.Join.ROUND
    }

  private val dotFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

  private val dotStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

  private val dotHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

  private val orderTextPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      textAlign = Paint.Align.CENTER
      isFakeBoldText = true
    }

  @ColorInt private var primaryColor: Int = 0xFF6750A4.toInt()
  @ColorInt private var onPrimaryColor: Int = 0xFFFFFFFF.toInt()
  @ColorInt private var idleDotColor: Int = 0xFFE8E2EC.toInt()
  @ColorInt private var dotBorderColor: Int = 0xFF79747E.toInt()

  init {
    isFocusable = true
    isClickable = false
  }

  fun setInputEnabled(enabled: Boolean) {
    if (isEnabledForInput == enabled) return
    isEnabledForInput = enabled
    if (!enabled && activePointerId != MotionEvent.INVALID_POINTER_ID) {
      cancelCurrentGesture(notifyClear = false)
    }
    invalidate()
  }

  fun setPalette(
    @ColorInt primary: Int,
    @ColorInt onPrimary: Int,
    @ColorInt idleDot: Int,
    @ColorInt dotBorder: Int,
  ) {
    if (
      primaryColor == primary &&
        onPrimaryColor == onPrimary &&
        idleDotColor == idleDot &&
        dotBorderColor == dotBorder
    ) {
      return
    }
    primaryColor = primary
    onPrimaryColor = onPrimary
    idleDotColor = idleDot
    dotBorderColor = dotBorder
    invalidate()
  }

  fun isGestureActive(): Boolean = activePointerId != MotionEvent.INVALID_POINTER_ID

  fun currentNodes(): List<Int> = selectedNodes.toList()

  fun setSelectedNodesExternal(nodes: List<Int>) {
    if (isGestureActive()) return
    if (selectedNodes == nodes) return
    selectedNodes.clear()
    selectedSet.clear()
    for (idx in nodes) {
      if (idx in 0..8 && selectedSet.add(idx)) {
        selectedNodes.add(idx)
      }
    }
    activeDragPoint = null
    invalidate()
  }

  fun clearPattern() {
    activePointerId = MotionEvent.INVALID_POINTER_ID
    activeDragPoint = null
    if (selectedNodes.isNotEmpty()) {
      selectedNodes.clear()
      selectedSet.clear()
    }
    invalidate()
  }

  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    val desiredPx = (240f * resources.displayMetrics.density).toInt()
    val wMode = MeasureSpec.getMode(widthMeasureSpec)
    val wSize = MeasureSpec.getSize(widthMeasureSpec)
    val hMode = MeasureSpec.getMode(heightMeasureSpec)
    val hSize = MeasureSpec.getSize(heightMeasureSpec)

    val measuredW =
      when (wMode) {
        MeasureSpec.EXACTLY -> wSize
        MeasureSpec.AT_MOST -> min(desiredPx, wSize)
        else -> desiredPx
      }
    val measuredH =
      when (hMode) {
        MeasureSpec.EXACTLY -> hSize
        MeasureSpec.AT_MOST -> min(measuredW, hSize)
        else -> measuredW
      }
    val side = min(measuredW, measuredH).coerceAtLeast(1)
    setMeasuredDimension(side, side)
  }

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    super.onSizeChanged(w, h, oldw, oldh)
    updateMetrics(w, h)
  }

  override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
    super.onLayout(changed, left, top, right, bottom)
    updateMetrics(right - left, bottom - top)
  }

  private fun updateMetrics(w: Int, h: Int) {
    metrics =
      PatternGeometry.computeGridMetrics(
        width = w,
        height = h,
        paddingLeft = paddingLeft,
        paddingTop = paddingTop,
        paddingRight = paddingRight,
        paddingBottom = paddingBottom,
      )
  }

  fun gridMetrics(): PatternGeometry.GridMetrics = metrics

  fun toGridRelativePoint(viewX: Float, viewY: Float): PointF =
    PointF(viewX - metrics.left, viewY - metrics.top)

  override fun onTouchEvent(event: MotionEvent): Boolean {
    if (!isEnabledForInput) return false

    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        parent?.requestDisallowInterceptTouchEvent(true)
        activePointerId = event.getPointerId(0)
        val x = event.x
        val y = event.y
        lastTouchX = x
        lastTouchY = y

        selectedNodes.clear()
        selectedSet.clear()
        activeDragPoint = PointF(x, y)

        val hit = PatternGeometry.hitTestDot(x, y, metrics)
        if (hit != null) {
          appendDotWithIntermediate(hit)
          performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        onNodesChangedListener?.invoke(selectedNodes.toList())
        invalidate()
        return true
      }

      MotionEvent.ACTION_MOVE -> {
        val pointerIndex = event.findPointerIndex(activePointerId)
        if (pointerIndex < 0) return false

        var addedAny = false
        val historySize = event.historySize
        for (h in 0 until historySize) {
          val hx = event.getHistoricalX(pointerIndex, h)
          val hy = event.getHistoricalY(pointerIndex, h)
          if (processSegment(lastTouchX, lastTouchY, hx, hy)) {
            addedAny = true
          }
          lastTouchX = hx
          lastTouchY = hy
        }

        val cx = event.getX(pointerIndex)
        val cy = event.getY(pointerIndex)
        if (processSegment(lastTouchX, lastTouchY, cx, cy)) {
          addedAny = true
        }
        lastTouchX = cx
        lastTouchY = cy
        activeDragPoint = PointF(cx, cy)

        if (addedAny) {
          performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
          onNodesChangedListener?.invoke(selectedNodes.toList())
        }
        invalidate()
        return true
      }

      MotionEvent.ACTION_POINTER_DOWN -> {
        return activePointerId != MotionEvent.INVALID_POINTER_ID
      }

      MotionEvent.ACTION_POINTER_UP -> {
        val pointerIndex = event.actionIndex
        val pointerId = event.getPointerId(pointerIndex)
        if (pointerId == activePointerId) {
          val ux = event.getX(pointerIndex)
          val uy = event.getY(pointerIndex)
          finishGestureAt(ux, uy)
        }
        return true
      }

      MotionEvent.ACTION_UP -> {
        if (activePointerId == MotionEvent.INVALID_POINTER_ID) return false
        val pointerIndex = event.findPointerIndex(activePointerId)
        if (pointerIndex < 0) {
          cancelCurrentGesture(notifyClear = true)
          return true
        }
        val ux = event.getX(pointerIndex)
        val uy = event.getY(pointerIndex)
        finishGestureAt(ux, uy)
        return true
      }

      MotionEvent.ACTION_CANCEL -> {
        cancelCurrentGesture(notifyClear = true)
        return true
      }
    }
    return super.onTouchEvent(event)
  }

  private fun finishGestureAt(endX: Float, endY: Float) {
    val addedOnUp = processSegment(lastTouchX, lastTouchY, endX, endY)
    activePointerId = MotionEvent.INVALID_POINTER_ID
    activeDragPoint = null
    parent?.requestDisallowInterceptTouchEvent(false)

    val finalNodes = selectedNodes.toList()
    if (addedOnUp) {
      onNodesChangedListener?.invoke(finalNodes)
    }
    invalidate()
    if (finalNodes.isNotEmpty()) {
      onPatternCompletedListener?.invoke(finalNodes)
    }
  }

  private fun cancelCurrentGesture(notifyClear: Boolean) {
    activePointerId = MotionEvent.INVALID_POINTER_ID
    activeDragPoint = null
    selectedNodes.clear()
    selectedSet.clear()
    parent?.requestDisallowInterceptTouchEvent(false)
    if (notifyClear) {
      onNodesChangedListener?.invoke(emptyList())
      onPatternCancelledListener?.invoke()
    }
    invalidate()
  }

  private fun processSegment(startX: Float, startY: Float, endX: Float, endY: Float): Boolean {
    val crossed =
      PatternGeometry.findCrossedDotsAlongSegment(
        startX = startX,
        startY = startY,
        endX = endX,
        endY = endY,
        metrics = metrics,
        alreadySelected = selectedSet,
      )
    if (crossed.isEmpty()) return false
    var added = false
    for (dot in crossed) {
      if (appendDotWithIntermediate(dot)) {
        added = true
      }
    }
    return added
  }

  private fun appendDotWithIntermediate(dot: Int): Boolean {
    if (dot !in 0..8 || dot in selectedSet) return false
    var added = false
    val previous = selectedNodes.lastOrNull()
    if (previous != null) {
      val mid = PatternGeometry.resolveCollinearIntermediateDot(previous, dot)
      if (mid != null && selectedSet.add(mid)) {
        selectedNodes.add(mid)
        added = true
      }
    }
    if (selectedSet.add(dot)) {
      selectedNodes.add(dot)
      added = true
    }
    return added
  }

  override fun onDraw(canvas: Canvas) {
    super.onDraw(canvas)
    val cell = metrics.cellSize
    if (cell <= 0f) return

    val density = resources.displayMetrics.density
    val lineStroke = (6f * density).coerceIn(cell * 0.05f, cell * 0.14f)
    val trailingStroke = (4f * density).coerceIn(cell * 0.035f, cell * 0.10f)
    val idleRadius = (10f * density).coerceIn(cell * 0.10f, cell * 0.20f)
    val selectedRadius = (14f * density).coerceIn(cell * 0.14f, cell * 0.27f)
    val haloRadius = (24f * density).coerceIn(selectedRadius * 1.35f, cell * 0.42f)
    val borderStroke = (1.5f * density).coerceAtLeast(1.5f)

    linePaint.color = primaryColor
    linePaint.strokeWidth = lineStroke

    if (selectedNodes.size >= 2) {
      for (i in 0 until selectedNodes.lastIndex) {
        val from = selectedNodes[i]
        val to = selectedNodes[i + 1]
        canvas.drawLine(
          metrics.centerX(from),
          metrics.centerY(from),
          metrics.centerX(to),
          metrics.centerY(to),
          linePaint,
        )
      }
    }

    val dragPt = activeDragPoint
    if (dragPt != null && selectedNodes.isNotEmpty()) {
      val lastIdx = selectedNodes.last()
      trailingLinePaint.color = applyAlpha(primaryColor, 0.45f)
      trailingLinePaint.strokeWidth = trailingStroke
      canvas.drawLine(
        metrics.centerX(lastIdx),
        metrics.centerY(lastIdx),
        dragPt.x,
        dragPt.y,
        trailingLinePaint,
      )
    }

    orderTextPaint.color = onPrimaryColor
    orderTextPaint.textSize = selectedRadius * 1.05f
    val fontMetrics = orderTextPaint.fontMetrics
    val textBaselineOffset = -(fontMetrics.ascent + fontMetrics.descent) / 2f

    for (idx in 0 until 9) {
      val cx = metrics.centerX(idx)
      val cy = metrics.centerY(idx)
      val orderIndex = selectedNodes.indexOf(idx)
      val isSelected = orderIndex >= 0

      if (isSelected) {
        dotHaloPaint.color = applyAlpha(primaryColor, 0.16f)
        canvas.drawCircle(cx, cy, haloRadius, dotHaloPaint)

        dotFillPaint.color = primaryColor
        canvas.drawCircle(cx, cy, selectedRadius, dotFillPaint)

        canvas.drawText((orderIndex + 1).toString(), cx, cy + textBaselineOffset, orderTextPaint)
      } else {
        dotFillPaint.color = idleDotColor
        canvas.drawCircle(cx, cy, idleRadius, dotFillPaint)

        dotStrokePaint.color = dotBorderColor
        dotStrokePaint.strokeWidth = borderStroke
        canvas.drawCircle(cx, cy, idleRadius, dotStrokePaint)
      }
    }
  }

  private fun applyAlpha(@ColorInt color: Int, factor: Float): Int {
    val alpha = ((color ushr 24) * factor).toInt().coerceIn(0, 255)
    return (color and 0x00FFFFFF) or (alpha shl 24)
  }
}
