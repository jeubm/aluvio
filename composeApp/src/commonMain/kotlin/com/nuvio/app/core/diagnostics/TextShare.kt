package com.nuvio.app.core.diagnostics

/** The system share sheet; the platform sets it at start-up. */
object TextShare {
    var share: ((String) -> Unit)? = null
}
