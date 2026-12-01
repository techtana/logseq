package com.logseq.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import java.io.File

/** A setting's value, stored by its key. */
interface VoiceNoteWidgetChoice {
  val key: String
}

/** The animated icon shown beside the voice note widget's mic. */
enum class VoiceNoteMotion(
  override val key: String,
  @StringRes val label: Int,
  @LayoutRes val layout: Int?,
  /** The icon's drawable, whose shape sets how wide the icon is for its height. */
  @DrawableRes val drawable: Int?,
) : VoiceNoteWidgetChoice {
  NONE("none", R.string.voice_note_widget_motion_none, null, null),
  WAVES("waves", R.string.voice_note_widget_motion_waves, R.layout.voice_note_motion_waves, R.drawable.voice_note_motion_waves),
  EQUALIZER("equalizer", R.string.voice_note_widget_motion_equalizer, R.layout.voice_note_motion_equalizer, R.drawable.voice_note_motion_equalizer),
  HEARTBEAT("heartbeat", R.string.voice_note_widget_motion_heartbeat, R.layout.voice_note_motion_heartbeat, R.drawable.voice_note_motion_heartbeat),
  ARROWS("arrows", R.string.voice_note_widget_motion_arrows, R.layout.voice_note_motion_arrows, R.drawable.voice_note_motion_arrows),
  SPARKLES("sparkles", R.string.voice_note_widget_motion_sparkles, R.layout.voice_note_motion_sparkles, R.drawable.voice_note_motion_sparkles),
  NOTES("notes", R.string.voice_note_widget_motion_notes, R.layout.voice_note_motion_notes, R.drawable.voice_note_motion_notes),
  GIF("gif", R.string.voice_note_widget_motion_gif, null, null),
}

enum class VoiceNoteMotionSides(override val key: String, @StringRes val label: Int) : VoiceNoteWidgetChoice {
  LEFT("left", R.string.voice_note_widget_side_left),
  RIGHT("right", R.string.voice_note_widget_side_right),
  BOTH("both", R.string.voice_note_widget_side_both),
}

/**
 * Which way the icons point. Icons are drawn pointing right, away from a mic
 * on their left, so the right icon is drawn as is when it points outward and
 * the left icon is mirrored.
 */
enum class VoiceNoteMotionDirection(override val key: String) : VoiceNoteWidgetChoice {
  OUTWARD("outward"),
  INWARD("inward"),
  RIGHT("right"),
  LEFT("left"),
}

/**
 * How far the icons sit from the mic: the share of a side's free space that
 * goes between the mic and its icon. The rest goes between the icon and the
 * widget's edge, so the gap grows with the widget.
 */
enum class VoiceNoteMotionSpacing(
  override val key: String,
  @StringRes val label: Int,
  val share: Float,
) : VoiceNoteWidgetChoice {
  CLOSE("close", R.string.voice_note_widget_spacing_close, 0f),
  BALANCED("balanced", R.string.voice_note_widget_spacing_balanced, 0.35f),
  WIDE("wide", R.string.voice_note_widget_spacing_wide, 0.7f),
}

/** How much of the room the widget's size allows the mic and icons fill. */
enum class VoiceNoteWidgetSize(
  override val key: String,
  @StringRes val label: Int,
  val fill: Float,
) : VoiceNoteWidgetChoice {
  SMALL("small", R.string.voice_note_widget_size_small, 0.55f),
  MEDIUM("medium", R.string.voice_note_widget_size_medium, 0.75f),
  LARGE("large", R.string.voice_note_widget_size_large, 1f),
}

/** The mic's, icons' and label's color. GIFs keep their own colors. */
enum class VoiceNoteIconColor(
  override val key: String,
  @StringRes val label: Int,
  @ColorRes val color: Int,
) : VoiceNoteWidgetChoice {
  WHITE("white", R.string.voice_note_widget_color_white, R.color.voice_note_widget_white),
  DARK("dark", R.string.voice_note_widget_color_dark, R.color.voice_note_widget_dark),
  BLUE("blue", R.string.voice_note_widget_color_blue, R.color.colorPrimary),
  WALLPAPER("wallpaper", R.string.voice_note_widget_color_wallpaper, R.color.voice_note_widget_wallpaper_icon),
}

enum class VoiceNoteBackgroundColor(
  override val key: String,
  @StringRes val label: Int,
  @ColorRes val color: Int,
) : VoiceNoteWidgetChoice {
  LOGSEQ("logseq", R.string.voice_note_widget_color_logseq, R.color.logoPrimary),
  BLUE("blue", R.string.voice_note_widget_color_blue, R.color.colorPrimary),
  DARK("dark", R.string.voice_note_widget_color_dark, R.color.voice_note_widget_dark),
  LIGHT("light", R.string.voice_note_widget_color_light, R.color.voice_note_widget_light),
  WALLPAPER("wallpaper", R.string.voice_note_widget_color_wallpaper, R.color.voice_note_widget_wallpaper_background),
}

enum class VoiceNoteBackgroundShape(
  override val key: String,
  @StringRes val label: Int,
  @DrawableRes val drawable: Int?,
) : VoiceNoteWidgetChoice {
  ROUNDED("rounded", R.string.voice_note_widget_shape_rounded, R.drawable.voice_note_widget_shape_rounded),
  PILL("pill", R.string.voice_note_widget_shape_pill, R.drawable.voice_note_widget_shape_pill),
  CIRCLE("circle", R.string.voice_note_widget_shape_circle, R.drawable.voice_note_widget_shape_circle),
  NONE("none", R.string.voice_note_widget_shape_none, null),
}

data class VoiceNoteWidgetStyle(
  val motion: VoiceNoteMotion,
  val sides: VoiceNoteMotionSides,
  val direction: VoiceNoteMotionDirection,
  val spacing: VoiceNoteMotionSpacing,
  val size: VoiceNoteWidgetSize,
  val iconColor: VoiceNoteIconColor,
  val background: VoiceNoteBackgroundColor,
  val shape: VoiceNoteBackgroundShape,
  /** Shown under the mic; blank hides it. */
  val label: String,
) {
  val flipLeft: Boolean
    get() = direction == VoiceNoteMotionDirection.OUTWARD || direction == VoiceNoteMotionDirection.LEFT

  val flipRight: Boolean
    get() = direction == VoiceNoteMotionDirection.INWARD || direction == VoiceNoteMotionDirection.LEFT

  val hasLabel: Boolean
    get() = label.isNotBlank()

  companion object {
    /** Used by widgets that were never configured. */
    fun default(context: Context) = VoiceNoteWidgetStyle(
      motion = VoiceNoteMotion.WAVES,
      sides = VoiceNoteMotionSides.BOTH,
      direction = VoiceNoteMotionDirection.OUTWARD,
      spacing = VoiceNoteMotionSpacing.BALANCED,
      size = VoiceNoteWidgetSize.MEDIUM,
      iconColor = VoiceNoteIconColor.WHITE,
      background = VoiceNoteBackgroundColor.LOGSEQ,
      shape = VoiceNoteBackgroundShape.ROUNDED,
      label = context.getString(R.string.voice_note_widget_label),
    )
  }
}

/** A GIF turned into frames that a ViewFlipper shows one after another. */
data class VoiceNoteGif(val frames: List<Bitmap>, val frameMs: Int)

/**
 * Each widget's style, in shared preferences, and its GIF frames, in app
 * files. Called on the main thread only, like the widget provider, so a
 * widget update never reads frames while they're being replaced.
 */
object VoiceNoteWidgetStore {
  private const val PREFS = "voice_note_widget"
  private const val LABEL = "label"
  private const val GIF_FRAMES = "gif_frames"
  private const val GIF_FRAME_MS = "gif_frame_ms"

  /** The stored settings with a choice from an enum. */
  private val CHOICES = listOf("motion", "sides", "direction", "spacing", "size", "icon_color", "background", "shape")

  private fun prefs(context: Context) =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  private fun gifDir(context: Context, widgetId: Int) =
    File(File(context.filesDir, "voice_note_widget"), widgetId.toString())

  fun style(context: Context, widgetId: Int): VoiceNoteWidgetStyle {
    val default = VoiceNoteWidgetStyle.default(context)
    val prefs = prefs(context)
    if (!prefs.contains("motion_$widgetId")) return default

    // A setting added after the widget was saved reads as its default.
    fun <T : VoiceNoteWidgetChoice> choice(name: String, entries: List<T>, fallback: T): T {
      val key = prefs.getString("${name}_$widgetId", null) ?: return fallback
      return entries.first { it.key == key }
    }
    return VoiceNoteWidgetStyle(
      motion = choice("motion", VoiceNoteMotion.entries, default.motion),
      sides = choice("sides", VoiceNoteMotionSides.entries, default.sides),
      direction = choice("direction", VoiceNoteMotionDirection.entries, default.direction),
      spacing = choice("spacing", VoiceNoteMotionSpacing.entries, default.spacing),
      size = choice("size", VoiceNoteWidgetSize.entries, default.size),
      iconColor = choice("icon_color", VoiceNoteIconColor.entries, default.iconColor),
      background = choice("background", VoiceNoteBackgroundColor.entries, default.background),
      shape = choice("shape", VoiceNoteBackgroundShape.entries, default.shape),
      label = prefs.getString("${LABEL}_$widgetId", null) ?: default.label,
    )
  }

  /** The widget's GIF frames, or null when its style doesn't use a GIF. */
  fun gif(context: Context, widgetId: Int): VoiceNoteGif? {
    if (style(context, widgetId).motion != VoiceNoteMotion.GIF) return null
    val prefs = prefs(context)
    val count = prefs.getInt("${GIF_FRAMES}_$widgetId", 0)
    val dir = gifDir(context, widgetId)
    val frames = (0 until count).map { index ->
      val file = File(dir, "$index.png")
      checkNotNull(BitmapFactory.decodeFile(file.path)) { "Missing voice note widget GIF frame $file" }
    }
    check(frames.isNotEmpty()) { "Voice note widget $widgetId uses a GIF but has no frames" }
    return VoiceNoteGif(frames, prefs.getInt("${GIF_FRAME_MS}_$widgetId", 0))
  }

  /** Saves the style; [gif] is required when the style uses a GIF and ignored otherwise. */
  fun save(context: Context, widgetId: Int, style: VoiceNoteWidgetStyle, gif: VoiceNoteGif?) {
    val dir = gifDir(context, widgetId)
    dir.deleteRecursively()
    val choices = mapOf(
      "motion" to style.motion,
      "sides" to style.sides,
      "direction" to style.direction,
      "spacing" to style.spacing,
      "size" to style.size,
      "icon_color" to style.iconColor,
      "background" to style.background,
      "shape" to style.shape,
    )
    check(choices.keys == CHOICES.toSet()) { "Every voice note widget setting must be saved" }
    val editor = prefs(context).edit()
    choices.forEach { (name, choice) -> editor.putString("${name}_$widgetId", choice.key) }
    editor
      .putString("${LABEL}_$widgetId", style.label)
      .remove("${GIF_FRAMES}_$widgetId")
      .remove("${GIF_FRAME_MS}_$widgetId")
    if (style.motion == VoiceNoteMotion.GIF) {
      val frames = requireNotNull(gif) { "A GIF style needs GIF frames" }
      check(dir.mkdirs()) { "Couldn't create $dir" }
      frames.frames.forEachIndexed { index, frame ->
        val file = File(dir, "$index.png")
        file.outputStream().use {
          check(frame.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Couldn't write $file" }
        }
      }
      editor
        .putInt("${GIF_FRAMES}_$widgetId", frames.frames.size)
        .putInt("${GIF_FRAME_MS}_$widgetId", frames.frameMs)
    }
    editor.apply()
  }

  fun delete(context: Context, widgetIds: IntArray) {
    val editor = prefs(context).edit()
    widgetIds.forEach { id ->
      keys(id).forEach(editor::remove)
      gifDir(context, id).deleteRecursively()
    }
    editor.apply()
  }

  /**
   * Moves settings to the widgets' new ids after they're restored from a
   * backup. An old id can be another widget's new id, so every old entry is
   * read before any new one is written.
   */
  fun restore(context: Context, oldIds: IntArray, newIds: IntArray) {
    val prefs = prefs(context)
    val saved = prefs.all
    val editor = prefs.edit()
    // Removals first: a later put of the same key in this edit wins.
    oldIds.forEach { id -> keys(id).forEach(editor::remove) }
    oldIds.zip(newIds).forEach { (oldId, newId) ->
      keys(oldId).zip(keys(newId)).forEach { (oldKey, newKey) ->
        when (val value = saved[oldKey]) {
          is String -> editor.putString(newKey, value)
          is Int -> editor.putInt(newKey, value)
          null -> Unit
          else -> error("Unexpected voice note widget setting $oldKey: $value")
        }
      }
    }
    editor.apply()

    val staged = oldIds.zip(newIds).mapNotNull { (oldId, newId) ->
      val oldDir = gifDir(context, oldId)
      if (!oldDir.exists()) return@mapNotNull null
      val stagedDir = File(oldDir.parentFile, "restoring-$oldId")
      check(oldDir.renameTo(stagedDir)) { "Couldn't move $oldDir to $stagedDir" }
      stagedDir to gifDir(context, newId)
    }
    staged.forEach { (stagedDir, newDir) ->
      newDir.deleteRecursively()
      check(stagedDir.renameTo(newDir)) { "Couldn't move $stagedDir to $newDir" }
    }
  }

  private fun keys(widgetId: Int) =
    (CHOICES + listOf(LABEL, GIF_FRAMES, GIF_FRAME_MS)).map { "${it}_$widgetId" }
}
