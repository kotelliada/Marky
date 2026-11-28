package io.kotelliada.marky.feature.note.presentation.note

import kotlin.time.Clock
import kotlin.time.Instant

class FakeClock(var now: Instant) : Clock {
    override fun now(): Instant = now
}
