package com.finnuen.lemonary

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import com.finnuen.lemonary.ui.SearchField
import com.finnuen.lemonary.ui.theme.LemonaryTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class UiSmokeInstrumentedTest {
  @get:Rule
  val rule = createComposeRule()

  @Test
  fun searchFieldShowsPlaceholderAndAcceptsText() {
    var value by mutableStateOf("")
    rule.setContent {
      LemonaryTheme {
        SearchField(
          value = value,
          onValueChange = { value = it },
          placeholder = "Search updates",
        )
      }
    }
    rule.onNodeWithText("Search updates").assertIsDisplayed()
    rule.onNode(hasSetTextAction()).performTextInput("example")
    rule.waitForIdle()
    assertEquals("example", value)
  }
}
