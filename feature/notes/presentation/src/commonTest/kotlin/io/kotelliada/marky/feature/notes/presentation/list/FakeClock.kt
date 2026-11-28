package io.kotelliada.marky.feature.notes.presentation.list

import kotlin.time.Clock
import kotlin.time.Instant

class FakeClock(var now: Instant) : Clock {
    override fun now(): Instant = now
}
