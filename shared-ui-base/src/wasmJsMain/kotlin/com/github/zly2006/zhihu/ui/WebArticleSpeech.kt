/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

@file:OptIn(ExperimentalWasmJsInterop::class)

package com.github.zly2006.zhihu.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.platform.UserMessageSink
import com.github.zly2006.zhihu.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.reading.splitReadingSpeechIntoChunks

@Composable
actual fun rememberArticleTtsState(): TtsState = WebArticleSpeech.state

@Composable
actual fun rememberArticleSpeechToggler(): (String, String) -> Unit {
    val messages = rememberUserMessageSink()
    return { title, content -> WebArticleSpeech.toggle(title, content, messages) }
}

/** 页面工具栏和操作菜单共享浏览器的一个朗读队列；停止后的旧事件不能再送入下一句。 */
private object WebArticleSpeech {
    private val supported = speechAvailable()
    private var session = 0
    var state by mutableStateOf(if (supported) TtsState.Ready else TtsState.Error)
        private set

    fun toggle(title: String, html: String, messages: UserMessageSink) {
        if (!supported) {
            messages.showShortMessage(ReaderStrings.browserSpeechUnavailable)
            return
        }
        val id = ++session
        if (state.isSpeaking) {
            cancelSpeech()
            state = TtsState.Ready
            return
        }
        val chunks = splitReadingSpeechIntoChunks(articleSpeechText(title, html)).iterator()

        fun next() {
            if (id != session) return
            if (!chunks.hasNext()) {
                state = TtsState.Ready
                return
            }
            state = TtsState.Speaking
            speak(chunks.next()) { error ->
                if (id == session) {
                    if (error == null) {
                        next()
                    } else {
                        state = TtsState.Ready
                        messages.showShortMessage(ReaderStrings.speechFailed(error))
                    }
                }
            }
        }
        next()
    }
}

private fun speechAvailable(): Boolean = js("!!window.speechSynthesis && typeof SpeechSynthesisUtterance === 'function'")

private fun cancelSpeech(): Unit = js("window.speechSynthesis.cancel()")

private fun speak(text: String, done: (String?) -> Unit): Unit = js(
    """{
        const utterance = new SpeechSynthesisUtterance(text);
        utterance.lang = 'zh-CN';
        utterance.onend = () => done(null);
        utterance.onerror = e => done(e.error);
        window.speechSynthesis.speak(utterance);
    }""",
)
