package com.logseq.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Build
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.core.os.BundleCompat
import kotlin.math.max
import kotlin.math.min

/**
 * Sizes in dp of the widget's content at one widget size, so the mic, icons,
 * gaps and label grow and shrink with the widget.
 */
data class VoiceNoteWidgetMetrics(
  /** Between the widget's edges and its content. */
  val marginX: Float,
  val marginY: Float,
  /** The mic's width and height, which is also the icons' height. */
  val mic: Float,
  val iconWidth: Float,
  /** Between the mic and each icon. */
  val gap: Float,
  val labelSize: Float,
  /** Between the mic and the label. */
  val labelGap: Float,
) {
  companion object {
    /** A single line of text is about this many times its text size high. */
    private const val LINE_HEIGHT = 1.35f
    /** The smallest gap between the mic and an icon, as a share of the mic's size. */
    private const val MIN_GAP = 0.1f
    /** Icons wider than this for their height are fitted into a box this shape. */
    const val MAX_ICON_ASPECT = 2f

    /**
     * [width] and [height] are the widget's size in dp. [iconAspect] is the
     * motion icon's width over its height, or 0 when there's no icon.
     */
    fun of(style: VoiceNoteWidgetStyle, width: Float, height: Float, iconAspect: Float): VoiceNoteWidgetMetrics {
      val edge = (min(width, height) * 0.08f).coerceIn(4f, 12f)
      val (marginX, marginY) = when (style.shape) {
        // The content stays inside the circle: the row through its middle
        // can be wider than the label's room below it.
        VoiceNoteBackgroundShape.CIRCLE -> {
          val diameter = min(width, height)
          (width - diameter * 0.86f) / 2 to (height - diameter * 0.74f) / 2
        }
        // Keeps the content clear of the pill's round ends, on its short sides.
        VoiceNoteBackgroundShape.PILL ->
          if (width >= height) max(edge, height * 0.2f) to edge else edge to max(edge, width * 0.2f)
        else -> edge to edge
      }
      val contentWidth = max(0f, width - 2 * marginX)
      val contentHeight = max(0f, height - 2 * marginY)

      val labelSize = if (style.hasLabel) (contentHeight * 0.17f).coerceIn(10f, 16f) else 0f
      val labelGap = labelSize * 0.2f
      val rowHeight = max(0f, contentHeight - labelSize * LINE_HEIGHT - labelGap)

      val aspect = min(iconAspect, MAX_ICON_ASPECT)
      val hasIcon = aspect > 0f
      val minGap = if (hasIcon) MIN_GAP else 0f
      // The mic is centered, so each side must fit an icon and its smallest gap.
      val micFits = min(rowHeight * 0.9f, contentWidth / (1 + 2 * (aspect + minGap)))
      val mic = micFits * style.size.fill
      val iconWidth = mic * aspect
      val extra = max(0f, (contentWidth - mic) / 2 - iconWidth - mic * minGap)
      return VoiceNoteWidgetMetrics(
        marginX = marginX,
        marginY = marginY,
        mic = mic,
        iconWidth = iconWidth,
        gap = if (hasIcon) mic * minGap + extra * style.spacing.share else 0f,
        labelSize = labelSize,
        labelGap = labelGap,
      )
    }
  }
}

/** Builds the widget's RemoteViews, used by the widget itself and by the settings preview. */
object VoiceNoteWidgetViews {
  /** Used when the launcher hasn't said how big the widget is: about a 2x1 widget. */
  private val UNKNOWN_SIZE = SizeF(168f, 80f)

  private const val DIP = TypedValue.COMPLEX_UNIT_DIP

  /**
   * The widget's views. On Android 12+ there's a layout for each size the
   * launcher shows the widget at, such as portrait and landscape, so
   * everything scales with the widget. Older versions use the layout's fixed
   * sizes.
   */
  fun forWidget(
    context: Context,
    manager: AppWidgetManager,
    widgetId: Int,
    style: VoiceNoteWidgetStyle,
    gif: VoiceNoteGif?,
    onClick: PendingIntent,
  ): RemoteViews =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      RemoteViews(sizes(manager, widgetId).associateWith { scaled(context, style, gif, onClick, it) })
    } else {
      fixed(context, style, gif, onClick)
    }

  /** The views at one size, for the settings preview, where a tap does nothing. */
  fun preview(context: Context, style: VoiceNoteWidgetStyle, gif: VoiceNoteGif?, size: SizeF): RemoteViews =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      scaled(context, style, gif, null, size)
    } else {
      fixed(context, style, gif, null)
    }

  /** The widget's size in dp as it appears on the home screen in portrait. */
  fun size(manager: AppWidgetManager, widgetId: Int): SizeF {
    val options = manager.getAppWidgetOptions(widgetId)
    val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
    return if (width > 0 && height > 0) SizeF(width.toFloat(), height.toFloat()) else UNKNOWN_SIZE
  }

  @RequiresApi(Build.VERSION_CODES.S)
  private fun sizes(manager: AppWidgetManager, widgetId: Int): List<SizeF> {
    val options = manager.getAppWidgetOptions(widgetId)
    val sizes = BundleCompat.getParcelableArrayList(options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
    return if (sizes.isNullOrEmpty()) listOf(size(manager, widgetId)) else sizes
  }

  private fun fixed(
    context: Context,
    style: VoiceNoteWidgetStyle,
    gif: VoiceNoteGif?,
    onClick: PendingIntent?,
  ): RemoteViews {
    val views = base(context, style, onClick)
    slots(style).forEach { (slot, flipped) ->
      views.addView(slot, motion(context.packageName, style, gif, flipped))
    }
    return views
  }

  @RequiresApi(Build.VERSION_CODES.S)
  private fun scaled(
    context: Context,
    style: VoiceNoteWidgetStyle,
    gif: VoiceNoteGif?,
    onClick: PendingIntent?,
    size: SizeF,
  ): RemoteViews {
    val metrics = VoiceNoteWidgetMetrics.of(style, size.width, size.height, iconAspect(context, style, gif))
    val iconColor = style.iconColor.color
    val views = base(context, style, onClick).apply {
      val content = R.id.voice_note_widget_content
      setViewLayoutMargin(content, RemoteViews.MARGIN_LEFT, metrics.marginX, DIP)
      setViewLayoutMargin(content, RemoteViews.MARGIN_RIGHT, metrics.marginX, DIP)
      setViewLayoutMargin(content, RemoteViews.MARGIN_TOP, metrics.marginY, DIP)
      setViewLayoutMargin(content, RemoteViews.MARGIN_BOTTOM, metrics.marginY, DIP)
      setColorStateList(R.id.voice_note_widget_background, "setImageTintList", style.background.color)

      setViewLayoutWidth(R.id.voice_note_widget_mic, metrics.mic, DIP)
      setViewLayoutHeight(R.id.voice_note_widget_mic, metrics.mic, DIP)
      setColorStateList(R.id.voice_note_widget_mic, "setImageTintList", iconColor)

      setTextViewTextSize(R.id.voice_note_widget_label, DIP, metrics.labelSize)
      setViewLayoutMargin(R.id.voice_note_widget_label, RemoteViews.MARGIN_TOP, metrics.labelGap, DIP)
      setColorStateList(R.id.voice_note_widget_label, "setTextColor", iconColor)
    }
    slots(style).forEach { (slot, flipped) ->
      val motion = motion(context.packageName, style, gif, flipped).apply {
        // The motion's own views, so each side's icon is found in its own slot.
        val icon = if (style.motion == VoiceNoteMotion.GIF) R.id.voice_note_motion_gif else R.id.voice_note_motion_icon
        setViewLayoutWidth(icon, metrics.iconWidth, DIP)
        setViewLayoutHeight(icon, metrics.mic, DIP)
        if (style.motion != VoiceNoteMotion.GIF) {
          setColorStateList(icon, "setIndeterminateTintList", iconColor)
        }
        val towardMic = if (slot == R.id.voice_note_motion_left) RemoteViews.MARGIN_RIGHT else RemoteViews.MARGIN_LEFT
        setViewLayoutMargin(R.id.voice_note_motion_frame, towardMic, metrics.gap, DIP)
      }
      views.addView(slot, motion)
    }
    return views
  }

  /** The views every Android version supports: click, background shape and label. */
  private fun base(context: Context, style: VoiceNoteWidgetStyle, onClick: PendingIntent?): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.voice_note_widget)
    if (onClick != null) {
      views.setOnClickPendingIntent(R.id.voice_note_widget_root, onClick)
    }
    val shape = style.shape.drawable
    if (shape == null) {
      views.setViewVisibility(R.id.voice_note_widget_background, View.GONE)
    } else {
      views.setImageViewResource(R.id.voice_note_widget_background, shape)
    }
    views.setTextViewText(R.id.voice_note_widget_label, style.label)
    views.setViewVisibility(R.id.voice_note_widget_label, if (style.hasLabel) View.VISIBLE else View.GONE)
    views.removeAllViews(R.id.voice_note_motion_left)
    views.removeAllViews(R.id.voice_note_motion_right)
    return views
  }

  /** The slots that show the motion, each with whether its icon is mirrored. */
  private fun slots(style: VoiceNoteWidgetStyle): List<Pair<Int, Boolean>> {
    if (style.motion == VoiceNoteMotion.NONE) return emptyList()
    val left = R.id.voice_note_motion_left to style.flipLeft
    val right = R.id.voice_note_motion_right to style.flipRight
    return when (style.sides) {
      VoiceNoteMotionSides.LEFT -> listOf(left)
      VoiceNoteMotionSides.RIGHT -> listOf(right)
      VoiceNoteMotionSides.BOTH -> listOf(left, right)
    }
  }

  /** The motion icon's width over its height, or 0 when there's no icon. */
  private fun iconAspect(context: Context, style: VoiceNoteWidgetStyle, gif: VoiceNoteGif?): Float =
    when (style.motion) {
      VoiceNoteMotion.NONE -> 0f
      VoiceNoteMotion.GIF -> {
        val frame = requireNotNull(gif) { "A GIF style needs GIF frames" }.frames.first()
        frame.width.toFloat() / frame.height
      }
      else -> {
        val drawable = checkNotNull(ContextCompat.getDrawable(context, requireNotNull(style.motion.drawable)))
        drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight
      }
    }

  private fun motion(
    packageName: String,
    style: VoiceNoteWidgetStyle,
    gif: VoiceNoteGif?,
    flipped: Boolean,
  ): RemoteViews {
    val content = if (style.motion == VoiceNoteMotion.GIF) {
      gifViews(packageName, requireNotNull(gif) { "A GIF style needs GIF frames" })
    } else {
      RemoteViews(packageName, requireNotNull(style.motion.layout))
    }
    val frame = if (flipped) R.layout.voice_note_motion_frame_flipped else R.layout.voice_note_motion_frame
    return RemoteViews(packageName, frame).apply {
      addView(R.id.voice_note_motion_frame, content)
    }
  }

  // Both sides add the same Bitmap objects, which RemoteViews sends only once.
  private fun gifViews(packageName: String, gif: VoiceNoteGif): RemoteViews =
    RemoteViews(packageName, R.layout.voice_note_motion_gif).apply {
      setInt(R.id.voice_note_motion_gif, "setFlipInterval", gif.frameMs)
      gif.frames.forEach { frame ->
        addView(
          R.id.voice_note_motion_gif,
          RemoteViews(packageName, R.layout.voice_note_motion_gif_frame).apply {
            setImageViewBitmap(R.id.voice_note_motion_gif_frame, frame)
          },
        )
      }
    }
}
