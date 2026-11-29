package io.kotelliada.marky.feature.search.presentation.search

import kotlin.time.Clock
import kotlin.time.Instant

class FakeClock(var now: Instant) : Clock {
    override fun now(): Instant = now
}
