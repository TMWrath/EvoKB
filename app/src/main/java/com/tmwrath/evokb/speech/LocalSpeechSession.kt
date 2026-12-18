package com.tmwrath.evokb.speech

/** Main-thread ownership: cancelled/editor-replaced sessions can never commit late results. */
class LocalSpeechSession {
    private var generation = 0
    private var active = false
    fun start(): Int { generation++; active = true; return generation }
    fun accepts(token: Int): Boolean = active && token == generation
    fun cancel() { active = false; generation++ }
    fun finish(token: Int) { if (accepts(token)) active = false }
}
