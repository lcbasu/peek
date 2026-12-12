package io.github.lcbasu.peek.app

import android.app.Application
import android.content.Context

class PeekApplication : Application() {
    val graph: AppGraph by lazy { AppGraph(this) }
}

/** The graph from any context in this process. */
val Context.graph: AppGraph get() = (applicationContext as PeekApplication).graph
