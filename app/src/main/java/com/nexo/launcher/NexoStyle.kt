package com.nexo.launcher

fun nexoDimForHour(hour: Int): Float = when (hour) {
    in 6..17 -> 0.04f
    in 18..21 -> 0.10f
    else -> 0.16f
}
