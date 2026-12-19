package io.bigmoeonedge.app.ui

/** What a failed call says: the dictionary's sentence, then the server's own message when it sent one. */
internal fun failed(what: String, e: Throwable): String = listOfNotNull(what, e.message?.takeIf { it.isNotBlank() }).joinToString(" ")
