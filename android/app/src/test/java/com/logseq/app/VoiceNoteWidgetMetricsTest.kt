package com.logseq.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceNoteWidgetMetricsTest {
  private val style = VoiceNoteWidgetStyle(
    motion = VoiceNoteMotion.WAVES,
    sides = VoiceNoteMotionSides.BOTH,
    direction = VoiceNoteMotionDirection.OUTWARD,
    spacing = VoiceNoteMotionSpacing.BALANCED,
    size = VoiceNoteWidgetSize.MEDIUM,
    iconColor = VoiceNoteIconColor.WHITE,
    background = VoiceNoteBackgroundColor.LOGSEQ,
    shape = VoiceNoteBackgroundShape.ROUNDED,
    label = "Voice note",
  )

  /** The waves icon is 28dp wide for 32dp high. */
  private val waves = 28f / 32f
  private val heartbeat = 48f / 32f

  private fun metrics(
    width: Float,
    height: Float,
    aspect: Float = waves,
    style: VoiceNoteWidgetStyle = this.style,
  ) = VoiceNoteWidgetMetrics.of(style, width, height, aspect)

  @Test
  fun gapGrowsWithWidth() {
    val narrow = metrics(170f, 80f)
    val wide = metrics(360f, 80f)
    assertEquals(narrow.mic, wide.mic, 0.01f)
    assertTrue(wide.gap > 2 * narrow.gap)
  }

  @Test
  fun micGrowsWithHeight() {
    assertTrue(metrics(360f, 180f).mic > 1.5f * metrics(360f, 80f).mic)
  }

  @Test
  fun contentFitsAtEverySize() {
    val widths = listOf(40f, 57f, 80f, 110f, 170f, 260f, 360f, 450f)
    val heights = listOf(40f, 57f, 80f, 110f, 180f, 280f)
    for (width in widths) for (height in heights) for (aspect in listOf(0f, waves, 1f, heartbeat, 4f))
      for (size in VoiceNoteWidgetSize.entries) for (spacing in VoiceNoteMotionSpacing.entries)
        for (shape in VoiceNoteBackgroundShape.entries) for (label in listOf("Voice note", "")) {
          val style = style.copy(size = size, spacing = spacing, shape = shape, label = label)
          val m = metrics(width, height, aspect, style)
          val case = "$width x $height, aspect $aspect, $style: $m"
          val rowWidth = m.mic + 2 * (m.iconWidth + m.gap)
          assertTrue(case, rowWidth <= width - 2 * m.marginX + 0.01f)
          val labelHeight = m.labelSize * 1.35f + m.labelGap
          assertTrue(case, m.mic + labelHeight <= height - 2 * m.marginY + 0.01f)
          assertTrue(case, m.marginX >= 0f && m.marginY >= 0f)
        }
  }

  @Test
  fun spacingSetsHowFarIconsSit() {
    val gaps = VoiceNoteMotionSpacing.entries.map { metrics(360f, 80f, style = style.copy(spacing = it)).gap }
    assertEquals(gaps.sorted(), gaps)
    assertTrue(gaps.first() < gaps.last() / 4)
  }

  @Test
  fun sizeSetsHowBigTheMicIs() {
    val mics = VoiceNoteWidgetSize.entries.map { metrics(170f, 80f, style = style.copy(size = it)).mic }
    assertEquals(mics.sorted(), mics)
    assertTrue(mics.first() < mics.last())
  }

  @Test
  fun aHiddenLabelLeavesRoomForTheMic() {
    val hidden = metrics(170f, 80f, style = style.copy(label = " "))
    assertEquals(0f, hidden.labelSize, 0f)
    assertTrue(hidden.mic > metrics(170f, 80f).mic)
  }

  @Test
  fun aCircleKeepsTheRowInsideIt() {
    for (label in listOf("Voice note", "")) {
      val m = metrics(170f, 80f, style = style.copy(shape = VoiceNoteBackgroundShape.CIRCLE, label = label))
      // The row's corners, from the widget's center: the content is centered,
      // with the label below the row.
      val labelHeight = m.labelSize * 1.35f + m.labelGap
      val halfWidth = m.mic / 2 + m.iconWidth + m.gap
      val top = (m.mic + labelHeight) / 2
      val corner = Math.hypot(halfWidth.toDouble(), top.toDouble())
      assertTrue("$m", corner <= 40.0)
    }
  }

  @Test
  fun noIconMeansNoGap() {
    val m = metrics(170f, 80f, aspect = 0f)
    assertEquals(0f, m.iconWidth, 0f)
    assertEquals(0f, m.gap, 0f)
  }

  @Test
  fun wideIconsFitATwoToOneBox() {
    val m = metrics(360f, 80f, aspect = 4f)
    assertEquals(m.mic * VoiceNoteWidgetMetrics.MAX_ICON_ASPECT, m.iconWidth, 0.01f)
  }
}
