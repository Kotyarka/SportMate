package ru.sportsnearby

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

class MapPanel @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {
    private val artwork = MapArtwork(context)
    private val pins = FrameLayout(context)
    private val controls = LinearLayout(context)
    private var catalog: FilterCatalog? = null
    private var events: List<SportEvent> = emptyList()
    private var zoomValue = 1f
    private var lastX = 0f
    private var lastY = 0f
    private var dragged = false
    private var clearSelection: (() -> Unit)? = null
    private var selectedIds: Set<String> = emptySet()

    var onMarkerClick: ((List<SportEvent>) -> Unit)? = null
    var onZoomChanged: ((Float) -> Unit)? = null
    var onLocationClick: (() -> Unit)? = null

    fun showMyLocation() {
        artwork.showLocation = true
        artwork.invalidate()
    }

    init {
        setBackgroundResource(R.drawable.bg_map)
        clipToOutline = true
        addView(artwork, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(pins, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        controls.orientation = LinearLayout.VERTICAL
        controls.addView(control(
            R.drawable.ic_pin,
            R.string.my_location,
            R.color.accent
        ) {
            onLocationClick?.invoke()
        })
        controls.addView(control(R.drawable.ic_plus, R.string.zoom_in, R.color.text_primary) { setZoom(zoomValue + 0.25f) })
        controls.addView(control(R.drawable.ic_minus, R.string.zoom_out, R.color.text_primary) { setZoom(zoomValue - 0.25f) })
        addView(controls, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            marginStart = context.dp(17f)
            topMargin = context.dp(100f)
        })
    }

    private fun control(icon: Int, description: Int, tint: Int, action: () -> Unit): ImageButton =
        ImageButton(context).apply {
            val size = context.dim(R.dimen.map_control_size)
            layoutParams = LinearLayout.LayoutParams(size, size).apply { bottomMargin = context.dp(5f) }
            background = context.roundBackground(R.color.map_control, 7f)
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(context.color(tint))
            scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
            contentDescription = context.getString(description)
            setOnClickListener { action() }
        }

    fun submitEvents(catalog: FilterCatalog, events: List<SportEvent>, selection: Set<String> = emptySet()) {
        selectedIds = selection
        this.catalog = catalog
        this.events = events
        rebuildPins()
    }

    fun setZoom(value: Float) {
        zoomValue = value.coerceIn(1f, 2.5f)
        artwork.zoom = zoomValue
        panTo(0f, 0f)
        rebuildPins()
        onZoomChanged?.invoke(zoomValue)
    }

    private fun panTo(x: Float, y: Float) {
        val limit = (zoomValue - 1f) / 2f
        artwork.offsetX = x.coerceIn(-width * limit, width * limit)
        artwork.offsetY = y.coerceIn(-height * limit, height * limit)
        artwork.invalidate()
        for (index in 0 until pins.childCount) {
            val marker = pins.getChildAt(index)
            marker.translationX = artwork.offsetX
            marker.translationY = artwork.offsetY
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (zoomValue <= 1f) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragged = false
                parent.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                dragged = true
                val dx = event.x - lastX
                val dy = event.y - lastY
                val oldY = artwork.offsetY
                panTo(artwork.offsetX + dx, oldY + dy)
                if (oldY == artwork.offsetY && kotlin.math.abs(dy) > kotlin.math.abs(dx)) {
                    parent.requestDisallowInterceptTouchEvent(false)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent.requestDisallowInterceptTouchEvent(false)
                if (event.actionMasked == MotionEvent.ACTION_UP && !dragged) performClick()
            }
        }
        lastX = event.x
        lastY = event.y
        return true
    }

    override fun performClick() = super.performClick()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        post { rebuildPins() }
    }

    private val mapScale: Float
        get() = minOf(width / 340f, height / 440f)

    private fun mapX(value: Float): Float =
        width / 2f + (value - 0.5f) * 340f * mapScale * zoomValue

    private fun mapY(value: Float): Float =
        height / 2f + (value - 0.5f) * 440f * mapScale * zoomValue

    private fun rebuildPins() {
        clearSelection = null
        pins.removeAllViews()
        val data = catalog ?: return
        if (width <= 0 || height <= 0 || events.isEmpty()) return

        val maxWidth = context.dim(R.dimen.map_marker_max_width)
        val markerHeight = context.dim(R.dimen.map_marker_height)
        val groups = mutableListOf<MutableList<SportEvent>>()
        events.forEach { event ->
            val x = mapX(event.mapX)
            val y = mapY(event.mapY)
            val nearby = groups.firstOrNull { group ->
                val g = group.first()
                val gx = mapX(g.mapX)
                val gy = mapY(g.mapY)
                kotlin.math.abs(x - gx) < maxWidth * 0.66f &&
                    kotlin.math.abs(y - gy) < markerHeight * 1.1f
            }
            if (nearby == null) groups.add(mutableListOf(event)) else nearby.add(event)
        }

        val occupied = mutableListOf<RectF>()
        groups.forEach { group ->
            val distinctSports = group.map { it.sport }.distinct()
            val colorId = when (distinctSports.singleOrNull()) {
                "football" -> R.color.marker_football
                "volleyball" -> R.color.marker_volleyball
                else -> R.color.marker_basketball
            }
            val free = group.sumOf { it.freePlaces }
            val symbol = distinctSports.map { data.symbol(it) }.distinct().joinToString(" ")
            val countLabel = context.placeText(free)
            val marker = TextView(context).apply {
                text = listOf(symbol, countLabel).filter { it.isNotBlank() }.joinToString(" ")
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                textSize = 12f
                setTextColor(context.color(R.color.on_accent))
                background = context.roundBackground(colorId, 22f)
                val pad = context.dim(R.dimen.map_marker_padding)
                setPadding(pad, 0, pad, 0)
                maxLines = 2
                isClickable = true
                isFocusable = true
                contentDescription = context.getString(R.string.marker_description,
                    distinctSports.joinToString { data.label(data.sports, it) }, countLabel)
                val normal = background
                fun highlight() {
                    clearSelection?.invoke()
                    clearSelection = {
                        background = normal
                        animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                    }
                    background = context.roundBackground(R.color.text_primary, 22f, R.color.accent_dark)
                    animate().scaleX(1.1f).scaleY(1.1f).setDuration(150).start()
                }
                val ids = group.map { it.id }.toSet()
                if (ids == selectedIds) highlight()
                setOnClickListener {
                    selectedIds = ids
                    highlight()
                    onMarkerClick?.invoke(group.toList())
                }
            }
            marker.measure(
                MeasureSpec.makeMeasureSpec(minOf(width, maxWidth), MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(markerHeight, MeasureSpec.EXACTLY)
            )
            val markerWidth = marker.measuredWidth
            val centerX = group.map { mapX(it.mapX) }.average().toFloat()
            val centerY = group.map { mapY(it.mapY) }.average().toFloat()
            val extraWidth = (width * (zoomValue - 1f) / 2).roundToInt()
            val extraHeight = (height * (zoomValue - 1f) / 2).roundToInt()
            val left = (centerX - markerWidth / 2f).roundToInt()
                .coerceIn(-extraWidth, extraWidth + (width - markerWidth).coerceAtLeast(0))
            val top0 = (centerY - markerHeight / 2f).roundToInt()
                .coerceIn(-extraHeight, extraHeight + (height - markerHeight).coerceAtLeast(0))
            var top = top0
            var attempts = 0
            fun markerRect() = RectF(left.toFloat(), top.toFloat(), (left + markerWidth).toFloat(), (top + markerHeight).toFloat())
            while (occupied.any { RectF.intersects(it, markerRect()) } && attempts < 12) {
                attempts++
                val offset = ((attempts + 1) / 2) * markerHeight * if (attempts % 2 == 0) -1 else 1
                top = (top0 + offset).coerceIn(0, (height - markerHeight).coerceAtLeast(0))
            }
            occupied.add(markerRect())
            pins.addView(marker, LayoutParams(markerWidth, markerHeight).apply {
                leftMargin = left
                topMargin = top
            })
        }
        panTo(artwork.offsetX, artwork.offsetY)
        controls.bringToFront()
    }
}

private class MapArtwork(context: Context) : View(context) {
    var showLocation = false
    var offsetX = 0f
    var offsetY = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val river = Path().apply {
        moveTo(-160f, -140f)
        lineTo(570f, -140f)
        lineTo(570f, -45f)
        lineTo(-160f, 139f)
        close()
    }
    private class Road(points: FloatArray, val outer: Float = 14f, val inner: Float = 10f) {
        val path = Path().apply {
            moveTo(points[0], points[1])
            for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
        }
    }
    private val roads = listOf(
        Road(floatArrayOf(-140f, 205f, 95f, 207f, 260f, 209f, 490f, 209f)),
        Road(floatArrayOf(90f, 105f, 91f, 440f, 91f, 640f), 12f, 8f),
        Road(floatArrayOf(241f, 93f, 244f, 443f, 244f, 640f), 12f, 8f),
        Road(floatArrayOf(-160f, 407f, 348f, 409f, 510f, 412f), 12f, 8f),
        Road(floatArrayOf(-160f, 245f, 80f, 288f, 226f, 306f, 500f, 335f), 13f, 8f),
        Road(floatArrayOf(-130f, 258f, 103f, 296f, 250f, 314f, 510f, 345f), 4f, 2f),
    )
    var zoom = 1f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(context.color(R.color.map_ground))
        if (width == 0 || height == 0) return
        canvas.save()
        val scale = minOf(width / 340f, height / 440f)

        canvas.translate(
            (width - 340f * scale) / 2f + offsetX,
            (height - 440f * scale) / 2f + offsetY
        )

        canvas.scale(scale, scale)
        canvas.scale(zoom, zoom, 170f, 220f)

        fun fill(color: Int) {
            paint.color = context.color(color)
            paint.style = Paint.Style.FILL
        }
        fun block(x: Float, y: Float, w: Float, h: Float, park: Boolean = false) {
            fill(if (park) R.color.map_park else R.color.map_building)
            canvas.drawRoundRect(x, y, x + w, y + h, 9f, 9f, paint)
            if (!park) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.9f
                paint.color = context.color(R.color.map_building_stroke)
                canvas.drawRoundRect(x, y, x + w, y + h, 9f, 9f, paint)
            }
        }
        fun road(road: Road) {
            paint.style = Paint.Style.STROKE
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeWidth = road.outer
            paint.color = context.color(R.color.map_road_outline)
            canvas.drawPath(road.path, paint)
            paint.strokeWidth = road.inner
            paint.color = context.color(R.color.map_road)
            canvas.drawPath(road.path, paint)
        }
        fun label(id: Int, x: Float, y: Float, angle: Float, size: Float, colorId: Int) {
            fill(colorId)
            paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            paint.textSize = size
            canvas.save()
            canvas.rotate(angle, x, y)
            canvas.drawText(context.getString(id), x, y, paint)
            canvas.restore()
        }

        fill(R.color.map_river)
        canvas.drawPath(river, paint)
        block(-64f, 89f, 145f, 22f, true)
        block(18f, 135f, 66f, 62f)
        block(115f, 119f, 83f, 63f)
        block(249f, 119f, 145f, 61f)
        block(14f, 226f, 71f, 65f)
        block(108f, 221f, 74f, 65f)
        block(200f, 225f, 160f, 204f, true)
        block(290f, 215f, 64f, 61f)
        block(16f, 323f, 68f, 81f)
        block(108f, 349f, 82f, 58f)
        block(291f, 328f, 76f, 78f)
        block(10f, 430f, 68f, 65f)
        block(109f, 430f, 80f, 65f)
        roads.forEach { road(it) }

        label(R.string.river_label, 116f, 80f, -14f, 11f, R.color.map_river_label)
        label(R.string.road_embankment, 12f, 213f, 4f, 9f, R.color.map_label)
        label(R.string.road_prospect, 253f, 185f, -89f, 9f, R.color.map_label)
        label(R.string.road_khamovniki, 118f, 412f, -90f, 9f, R.color.map_label)

        if (showLocation) {
            fill(R.color.map_road)
            canvas.drawCircle(301f, 270f, 14f, paint)

            fill(R.color.map_location)
            canvas.drawCircle(301f, 270f, 8f, paint)
        }
        canvas.restore()
    }
}
