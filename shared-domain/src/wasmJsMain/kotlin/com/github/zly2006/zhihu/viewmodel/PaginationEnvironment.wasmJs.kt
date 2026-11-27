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

@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package com.github.zly2006.zhihu.viewmodel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.github.zly2006.zhihu.account.ZhihuAccountStore
import com.github.zly2006.zhihu.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.notification.NotificationSettingsStore
import com.github.zly2006.zhihu.notification.rememberNotificationSettingsStore
import com.github.zly2006.zhihu.platform.PlainTextClipboard
import com.github.zly2006.zhihu.platform.rememberPlainTextClipboard
import com.github.zly2006.zhihu.util.ARTICLE_EXPORT_TEMPLATE_ASSET
import com.github.zly2006.zhihu.util.buildArticleExportFileName
import com.github.zly2006.zhihu.util.buildArticleExportHtml
import com.github.zly2006.zhihu.util.inlineArticleExportImagesInHtml
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.js.JsAny
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine

@Composable
actual fun rememberPaginationEnvironment(allowGuestAccess: Boolean): PaginationEnvironment {
    val store = rememberZhihuAccountStore()
    val notifications = rememberNotificationSettingsStore()
    val clipboard = rememberPlainTextClipboard()
    return remember(store, notifications, clipboard, allowGuestAccess) {
        WebPaginationEnvironment(notifications, store, allowGuestAccess, clipboard)
    }
}

private class WebPaginationEnvironment(
    notifications: NotificationSettingsStore,
    accountStore: ZhihuAccountStore,
    allowGuestAccess: Boolean,
    private val clipboard: PlainTextClipboard,
) : StoredPaginationEnvironment(notifications, accountStore, allowGuestAccess) {
    override fun setPlainTextClipboard(label: String, text: String) = clipboard(label, text)

    override suspend fun exportHtml(content: DataHolder.Content, includeAppAttribution: Boolean): String {
        val template = readExportResource(ARTICLE_EXPORT_TEMPLATE_ASSET, image = false)
        check("{{bodyHtml}}" in template && "{{title}}" in template) { DomainStrings.missingExportAsset(ARTICLE_EXPORT_TEMPLATE_ASSET) }
        var linkedImages = 0
        val html = inlineArticleExportImagesInHtml(
            html = buildArticleExportHtml({ template }, content, includeAppAttribution),
            useOriginalOnImageFetchFailure = true,
        ) { url ->
            try {
                readExportResource(url, image = true)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                linkedImages++
                throw error
            }
        }
        val fileName = buildArticleExportFileName(content, "html")
        check(downloadHtml(fileName, html)) { DomainStrings.cannotCreateDownloadFile }
        return if (linkedImages == 0) {
            DomainStrings.webHtmlDownloadRequested(fileName)
        } else {
            DomainStrings.webHtmlDownloadWithLinkedImages(fileName, linkedImages)
        }
    }
}

private suspend fun readExportResource(url: String, image: Boolean): String = suspendCancellableCoroutine { continuation ->
    val request = readBrowserExportResource(url, image) { success, text ->
        if (continuation.isActive) {
            if (success) continuation.resume(text) else continuation.resumeWithException(IllegalStateException(DomainStrings.webExportResourceFailed))
        }
    }
    continuation.invokeOnCancellation { request.abort() }
}

private external interface BrowserExportRead : JsAny {
    fun abort()
}

/** 不借用账号请求桥；跨域图片仅允许浏览器正常 CORS 匿名读取，重定向不能扩大目标范围。 */
@JsFun(
    """(source, image, done) => {
        const controller = new AbortController();
        const reader = new FileReader();
        const abort = () => { controller.abort(); if (reader.readyState === 1) reader.abort(); };
        const timer = setTimeout(abort, 15000);
        (async () => {
            try {
                const url = new URL(source, document.baseURI);
                if (url.username || url.password || (image ? url.protocol !== 'https:' :
                    url.origin !== location.origin || !['http:', 'https:'].includes(url.protocol))) throw new Error();
                const response = await fetch(url.href, {
                    credentials: 'omit', redirect: 'error', referrerPolicy: 'no-referrer', signal: controller.signal
                });
                if (!response.ok || !response.body) throw new Error();
                const mime = (response.headers.get('content-type') || '').split(';')[0].trim().toLowerCase();
                if (image && !['image/jpeg', 'image/png', 'image/gif', 'image/webp', 'image/bmp',
                    'image/avif', 'image/svg+xml', 'image/heic', 'image/heif'].includes(mime)) throw new Error();
                const limit = image ? 33554432 : 2097152;
                const stream = response.body.getReader();
                let size = 0;
                const parts = [];
                try {
                    while (true) {
                        const part = await stream.read();
                        if (part.done) break;
                        size += part.value.byteLength;
                        if (size > limit) throw new Error();
                        parts.push(part.value);
                    }
                } finally { await stream.cancel(); stream.releaseLock(); }
                if (!size) throw new Error();
                const blob = new Blob(parts, {type: mime});
                const result = image ? await new Promise((resolve, reject) => {
                    reader.onload = () => resolve(reader.result);
                    reader.onerror = reader.onabort = () => reject(new Error());
                    reader.readAsDataURL(blob);
                }) : await blob.text();
                if (controller.signal.aborted) throw new Error();
                done(true, result);
            } catch { done(false, ''); }
            finally { clearTimeout(timer); abort(); reader.onload = reader.onerror = reader.onabort = null; }
        })();
        return {abort};
    }""",
)
private external fun readBrowserExportResource(source: String, image: Boolean, done: (Boolean, String) -> Unit): BrowserExportRead

@JsFun(
    """(name, html) => {
        let url, link;
        try {
            url = URL.createObjectURL(new Blob([html], {type: 'text/html;charset=utf-8'}));
            link = document.createElement('a');
            link.href = url;
            link.download = name;
            link.hidden = true;
            document.body.appendChild(link);
            link.click();
            return true;
        } catch { return false; }
        finally {
            if (link) link.remove();
            if (url) setTimeout(() => URL.revokeObjectURL(url), 60000);
        }
    }""",
)
private external fun downloadHtml(name: String, html: String): Boolean
