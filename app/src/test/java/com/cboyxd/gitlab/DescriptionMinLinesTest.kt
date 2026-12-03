package com.cboyxd.gitlab

import com.cboyxd.gitlab.ui.screens.descriptionMinLines
import org.junit.Assert.assertEquals
import org.junit.Test

/** The New project Description field reserves one line in a compact window and two everywhere else. */
class DescriptionMinLinesTest {
  @Test fun `compact window reserves one line so the label stays whole above the keyboard`() {
    assertEquals(1, descriptionMinLines(compact = true))
  }

  @Test fun `regular window keeps two reserved lines`() {
    assertEquals(2, descriptionMinLines(compact = false))
  }
}
