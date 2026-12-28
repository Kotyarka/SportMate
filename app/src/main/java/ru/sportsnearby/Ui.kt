package ru.sportsnearby

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import java.util.Locale

fun Context.color(@ColorRes id: Int) = ContextCompat.getColor(this, id)
fun Context.dp(value: Float) = (value * resources.displayMetrics.density + 0.5f).toInt()
fun Context.dim(id: Int) = resources.getDimensionPixelSize(id)
fun Context.roundBackground(@ColorRes fill: Int, radius: Float, @ColorRes stroke: Int? = null) =
    GradientDrawable().apply {
        setColor(color(fill))
        cornerRadius = dp(radius).toFloat()
        stroke?.let { setStroke(dim(R.dimen.chip_stroke), color(it)) }
    }

fun Context.ruResources(): Resources {
    val configuration = Configuration(resources.configuration)
    configuration.setLocale(Locale.forLanguageTag("ru"))
    return createConfigurationContext(configuration).resources
}

fun Context.placeText(n: Int) = ruResources().getQuantityString(R.plurals.places, n, n)
fun Context.showEventsText(n: Int) = ruResources().getQuantityString(R.plurals.show_events, n, n)

fun LinearLayout.renderChips(options: List<Option>, selected: String, outlined: Boolean, onSelect: (String) -> Unit) {
    removeAllViews()
    options.forEachIndexed { index, option ->
        val checked = option.id == selected
        val chip = TextView(context).apply {
            text = option.label
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            isSelected = checked
            isClickable = true
            isFocusable = true
            background = if (outlined) {
                context.roundBackground(R.color.surface, 24f, if (checked) R.color.accent_dark else R.color.outline)
            } else {
                context.roundBackground(if (checked) R.color.accent else R.color.surface_high, 24f)
            }
            setTextColor(context.color(
                if (outlined && checked) R.color.accent_dark
                else if (!outlined && checked) R.color.on_accent
                else R.color.text_primary
            ))
            val pad = context.dim(R.dimen.chip_horizontal_padding)
            setPadding(pad, 0, pad, 0)
            setOnClickListener { onSelect(option.id) }
        }
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, context.dim(R.dimen.chip_height))
        if (index != 0) lp.marginStart = context.dim(R.dimen.chip_gap)
        addView(chip, lp)
    }
}

fun View.visible(show: Boolean) { visibility = if (show) View.VISIBLE else View.GONE }
