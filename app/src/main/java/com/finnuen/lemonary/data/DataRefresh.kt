package com.finnuen.lemonary.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Process-wide counter bumped after local data changes (including background sync). */
object DataRefresh {
  private val _version = MutableStateFlow(0L)
  val version: StateFlow<Long> = _version

  fun notifyChanged() {
    _version.value = _version.value + 1
  }
}
