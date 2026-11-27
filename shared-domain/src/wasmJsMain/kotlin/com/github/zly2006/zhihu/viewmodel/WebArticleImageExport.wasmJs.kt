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

import com.fleeksoft.ksoup.Ksoup
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.i18n.AppLocale
import com.github.zly2006.zhihu.platform.WebImageOperation
import com.github.zly2006.zhihu.platform.awaitWebImageOperation
import com.github.zly2006.zhihu.platform.webImageRuntime
import com.github.zly2006.zhihu.util.buildArticleExportFileName
import com.github.zly2006.zhihu.util.buildArticleExportHtml
import kotlin.js.JsAny
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job

internal suspend fun exportWebArticleImage(
    content: DataHolder.Content,
    includeAppAttribution: Boolean,
    extraSectionsHtml: String,
): ArticleExportResult {
    val template = loadWebExportTemplate()
    val document = Ksoup.parse(
        buildArticleExportHtml(
            loadAssetText = { template },
            content = content,
            includeAppAttribution = includeAppAttribution,
            extraSectionsHtml = extraSectionsHtml,
        ),
    )
    // 在进入浏览器解析器前移走所有远端资源；DOMParser 的“惰性文档”也不能作为网络隔离边界。
    document.select("img").forEach { image ->
        image.attr("data-zhihu-export-source", image.attr("src"))
        image.removeAttr("src")
        image.removeAttr("srcset")
        image.removeAttr("sizes")
    }
    document.select("script, link, base, iframe, object, embed, video, audio").remove()
    document.head().prependElement("meta")
        .attr("http-equiv", "Content-Security-Policy")
        .attr(
            "content",
            "default-src 'none'; img-src data: blob:; style-src 'unsafe-inline'; font-src data: blob:; " +
                "script-src 'none'; connect-src 'none'; base-uri 'none'; form-action 'none'; frame-src 'self' about:",
        )
    ensureExportAccountActive()
    val job = currentCoroutineContext().job
    return awaitWebImageOperation { done ->
        renderWebArticleImage(
            runtime = webImageRuntime,
            html = document.outerHtml(),
            fileName = buildArticleExportFileName(content, "png"),
            language = AppLocale.languageTag,
            isActive = { job.isActive },
            done = done,
        )
    }
}

/** 分条 Canvas 绘制及连续 zlib/IDAT 编码；从未创建正文全高 Canvas，也不把长图悄悄拆成多张。 */
@JsFun(
    """(runtime, html, fileName, language, isActive, done) => {
        const controller = new AbortController();
        const signal = controller.signal;
        const panel = runtime.panel(language, controller, 'image', isActive);
        const t = (zh, en) => runtime.text(language, zh, en);
        let frame;
        let writer;
        let drain;
        const objectUrls = new Set();
        const fontFaces = [];
        const localUrl = blob => { const url = URL.createObjectURL(blob); objectUrls.add(url); return url; };
        const resourceBudget = {bytes: 0, pixels: 0};
        let missingImages = 0;
        let missingMath = 0;
        const budget = (bytes, pixels) => {
            resourceBudget.bytes += bytes;
            resourceBudget.pixels += pixels;
            if (resourceBudget.bytes > 134217728 || resourceBudget.pixels > 32000000) throw new Error('size');
        };
        const check = () => signal.throwIfAborted();
        const yieldToBrowser = () => runtime.wait(new Promise(resolve => setTimeout(resolve, 0)), signal);
        const placeholder = (node, formula = '') => {
            const replacement = node.ownerDocument.createElement('span');
            replacement.className = 'export-image-placeholder';
            replacement.style.cssText = 'display:inline-block;max-width:100%;overflow-wrap:anywhere;color:#9f1239;background:#fff1f2;padding:4px';
            if (formula) {
                missingMath++;
                replacement.textContent = t('[公式未能绘制，保留 LaTeX] ', '[Formula could not be rendered; LaTeX preserved] ') + formula;
            } else {
                missingImages++;
                replacement.textContent = t('[图片无法匿名读取或解码]', '[Image could not be read anonymously or decoded]') +
                    (node.getAttribute('alt') ? ' ' + node.getAttribute('alt') : '');
            }
            node.replaceWith(replacement);
        };
        const addFootnotes = doc => {
            if (doc.getElementById('zhihu-plus-footnotes')) return;
            const references = Array.from(doc.querySelectorAll('sup[data-draft-type="reference"]'));
            if (!references.length) return;
            const container = doc.createElement('div');
            container.id = 'zhihu-plus-footnotes';
            const heading = doc.createElement('h4');
            heading.textContent = t('参考资料', 'References');
            const list = doc.createElement('ol');
            references.forEach((reference, index) => {
                const number = reference.getAttribute('data-numero') || String(index + 1);
                const item = doc.createElement('li');
                if (/^[1-9][0-9]*$/.test(number)) item.value = Number(number);
                const label = reference.getAttribute('data-text') || '';
                const url = reference.getAttribute('data-url') || '';
                // common 已校验链接；这里只创建静态文本节点，不执行脚注脚本或拼入 HTML。
                item.textContent = label + (url ? (label ? ' — ' : '') + url : '');
                list.appendChild(item);
            });
            container.append(heading, list);
            (doc.querySelector('.RichContent-inner') || doc.body).appendChild(container);
        };
        const loadMath = async doc => {
            let module;
            try { module = await runtime.wait(import('katex'), signal); } catch { throw new Error('assets'); }
            const katex = module.default || module;
            const cssUrl = new URL('export/katex/katex.min.css', document.baseURI);
            const css = await (await runtime.read(cssUrl.href, 'text', signal)).text();
            const definitions = Array.from(css.matchAll(/@font-face\s*\{([^}]+)\}/g));
            if (!definitions.length) throw new Error('assets');
            for (const definition of definitions) {
                check();
                const property = name => {
                    const match = new RegExp('(?:^|;)\\s*' + name + '\\s*:\\s*([^;]+)').exec(definition[1]);
                    return match ? match[1].trim().replace(/^['"]|['"]$/g, '') : '';
                };
                const source = /url\(\s*['"]?([^)'"\s]+\.woff2)['"]?\s*\)/.exec(definition[1]);
                if (!source || !property('font-family')) throw new Error('assets');
                const fontUrl = new URL(source[1], cssUrl);
                const blob = await runtime.read(fontUrl.href, 'font', signal);
                const face = new FontFace(property('font-family'), await blob.arrayBuffer(), {
                    style: property('font-style') || 'normal', weight: property('font-weight') || 'normal'
                });
                try { await runtime.wait(face.load(), signal); } catch { throw new Error('fonts'); }
                // 输出 Canvas 位于主 document，离屏布局和库内资源位于 frame；两处均使用同一字体。
                document.fonts.add(face);
                doc.fonts.add(face);
                fontFaces.push(face);
            }
            const remainingCss = css.replace(/@font-face\s*\{[^}]+\}/g, '');
            if (/url\s*\(|@import/i.test(remainingCss)) throw new Error('assets');
            const style = doc.createElement('style');
            style.textContent = remainingCss;
            doc.head.appendChild(style);
            return katex;
        };
        const normalizeImage = async (node, blob) => {
            const decoded = await runtime.decode(blob, signal);
            try {
                const original = decoded.image;
                const avatar = node.classList.contains('author-avatar');
                const comment = node.classList.contains('comment-image');
                const formula = node.hasAttribute('eeimg') || node.classList.contains('ee_img');
                // 仅限制解码后内存，保留原图纵横比；头像裁剪由模板的 object-fit:cover 和渲染器负责。
                const resize = avatar
                    ? Math.min(1, 112 / Math.min(original.naturalWidth, original.naturalHeight))
                    : Math.min(1, (comment ? 480 : 1360) / original.naturalWidth, comment ? 480 / original.naturalHeight : 1);
                const width = Math.max(1, Math.round(original.naturalWidth * resize));
                const height = Math.max(1, Math.round(original.naturalHeight * resize));
                // 超长原图不先展平为一张巨幅 Canvas；保留已解码的 img，由正文条带绘制连续捕获。
                if (width > 4096 || height > 4096 || width * height > 2000000) {
                    budget(blob.size, original.naturalWidth * original.naturalHeight);
                    node.src = localUrl(blob);
                } else {
                    const canvas = document.createElement('canvas');
                    try {
                        canvas.width = width; canvas.height = height;
                        const context = canvas.getContext('2d');
                        if (!context) throw new Error('canvas');
                        context.drawImage(original, 0, 0, width, height);
                        const normalized = await runtime.canvasBlob(canvas, signal);
                        budget(normalized.size, width * height);
                        node.src = localUrl(normalized);
                    } finally { canvas.width = canvas.height = 0; }
                }
                node.loading = 'eager';
                if (formula) {
                    node.style.display = node.getAttribute('eeimg') === '2' ? 'block' : 'inline-block';
                    node.style.margin = node.getAttribute('eeimg') === '2' ? '16px auto' : '0 0.12em';
                    node.style.maxWidth = '100%';
                }
                await runtime.wait(node.decode(), signal);
            } finally { decoded.release(); }
        };
        const prepareResources = async doc => {
            const images = Array.from(doc.querySelectorAll('img[data-zhihu-export-source]'));
            const formulaOf = node => {
                const source = node.getAttribute('data-zhihu-export-source') || '';
                let url;
                try { url = new URL(source); } catch {}
                const equation = url && url.hostname === 'www.zhihu.com' && url.pathname === '/equation';
                if (!node.hasAttribute('eeimg') && !node.classList.contains('ee_img') && !equation) return '';
                return (equation ? url.searchParams.get('tex') : '') || node.getAttribute('alt') || '';
            };
            const hasMath = images.some(node => formulaOf(node));
            const katex = hasMath ? await loadMath(doc) : null;
            for (let index = 0; index < images.length; index++) {
                check();
                const node = images[index];
                const source = node.getAttribute('data-zhihu-export-source') || '';
                const formula = formulaOf(node);
                panel.status(t('正在准备图片和公式 ', 'Preparing images and formulas ') + (index + 1) + '/' + images.length);
                if (formula && formula.length <= 65536) {
                    const math = doc.createElement(node.getAttribute('eeimg') === '2' ? 'div' : 'span');
                    try {
                        katex.render(formula, math, {
                            displayMode: node.getAttribute('eeimg') === '2', output: 'html',
                            throwOnError: true, trust: false, strict: 'warn', maxExpand: 1000, maxSize: 20
                        });
                        math.setAttribute('aria-label', formula);
                        node.replaceWith(math);
                        continue;
                    } catch { /* 不支持的 TeX 先尝试原公式图片，仍失败则保留完整原文并明示。 */ }
                }
                try {
                    // 顺序解码且立即释放原始 Blob，不为相距很远的重复 URL 保留所有原图。
                    const blob = await runtime.read(source, 'image', signal);
                    await normalizeImage(node, blob);
                } catch (error) {
                    check();
                    if (['size', 'image-size', 'canvas', 'encode'].includes(error && error.message)) throw error;
                    placeholder(node, formula);
                }
                await yieldToBrowser();
            }
            try { await runtime.wait(doc.fonts.ready, signal); await runtime.wait(document.fonts.ready, signal); }
            catch { throw new Error('fonts'); }
            for (const formula of doc.querySelectorAll('.katex-display')) {
                const inner = formula.querySelector('.katex');
                if (inner && inner.getBoundingClientRect().width > formula.clientWidth && formula.clientWidth > 0) {
                    const size = parseFloat(doc.defaultView.getComputedStyle(inner).fontSize);
                    inner.style.fontSize = (size * formula.clientWidth / inner.getBoundingClientRect().width) + 'px';
                }
            }
        };
        const crcTable = new Uint32Array(256);
        for (let n = 0; n < 256; n++) {
            let c = n;
            for (let bit = 0; bit < 8; bit++) c = (c & 1) ? (0xedb88320 ^ (c >>> 1)) : (c >>> 1);
            crcTable[n] = c >>> 0;
        }
        const pngChunk = (type, bytes) => {
            const chunk = new Uint8Array(bytes.byteLength + 12);
            const view = new DataView(chunk.buffer);
            view.setUint32(0, bytes.byteLength);
            for (let index = 0; index < 4; index++) chunk[4 + index] = type.charCodeAt(index);
            chunk.set(bytes, 8);
            let crc = 0xffffffff;
            for (let index = 4; index < chunk.length - 4; index++) crc = crcTable[(crc ^ chunk[index]) & 255] ^ (crc >>> 8);
            view.setUint32(chunk.length - 4, (crc ^ 0xffffffff) >>> 0);
            return chunk;
        };
        const encode = async (doc, render) => {
            if (typeof CompressionStream !== 'function') throw new Error('compression');
            const scale = 2;
            const page = doc.querySelector('.page');
            const pageBounds = page.getBoundingClientRect();
            const view = doc.defaultView;
            const bodyStyle = view.getComputedStyle(doc.body);
            // 根 scrollHeight 至少是视口高；按 .page 边界及其实际滚动溢出测量，body 的外圈 padding 只计一次。
            const widthCss = Math.ceil(Math.max(752, view.scrollX + Math.max(
                pageBounds.right + parseFloat(bodyStyle.paddingRight), pageBounds.left + page.clientLeft + page.scrollWidth
            )));
            const heightCss = Math.ceil(view.scrollY + Math.max(
                pageBounds.bottom + parseFloat(bodyStyle.paddingBottom), pageBounds.top + page.clientTop + page.scrollHeight
            ));
            const width = Math.ceil(widthCss * scale);
            const height = Math.ceil(heightCss * scale);
            if (!Number.isSafeInteger(width) || !Number.isSafeInteger(height) || width < 1 || height < 1 ||
                width > 8192 || heightCss >= 16000000 || height > 0x7fffffff) throw new Error('layout');
            const header = new Uint8Array(13);
            const headerView = new DataView(header.buffer);
            headerView.setUint32(0, width); headerView.setUint32(4, height);
            header[8] = 8; header[9] = 6;
            // CSS 96 dpi 的 2 倍绘制，pHYs 与真实像素比例一致。
            const physical = new Uint8Array(9);
            const physicalView = new DataView(physical.buffer);
            physicalView.setUint32(0, 7559); physicalView.setUint32(4, 7559); physical[8] = 1;
            const chunks = [new Uint8Array([137,80,78,71,13,10,26,10]), pngChunk('IHDR', header), pngChunk('pHYs', physical)];
            let compressedSize = 0;
            let compression;
            try { compression = new CompressionStream('deflate'); } catch { throw new Error('compression'); }
            writer = compression.writable.getWriter();
            const reader = compression.readable.getReader();
            let drainError;
            // 所有条带共用一个 zlib 流；IDAT 分块不是独立 PNG 或独立 deflate 流。
            drain = (async () => {
                try {
                    while (true) {
                        const value = await reader.read();
                        if (value.done) break;
                        compressedSize += value.value.byteLength + 12;
                        if (compressedSize > 268435456) throw new Error('size');
                        // 及时移交不可变 Blob，让最终文件组合不再复制所有压缩字节数组。
                        chunks.push(new Blob([pngChunk('IDAT', value.value)]));
                    }
                } catch (error) { drainError = error; await reader.cancel(error).catch(() => {}); }
                finally { reader.releaseLock(); }
            })();
            const rowsPerTile = Math.max(1, Math.min(1024, Math.floor(2000000 / width)));
            let writtenRows = 0;
            for (let y = 0; y < height; y += rowsPerTile) {
                check();
                if (drainError) throw drainError;
                const rows = Math.min(rowsPerTile, height - y);
                panel.status(t('正在绘制完整长图 ', 'Rendering the complete image ') + Math.floor(y * 100 / height) + '%');
                const canvas = document.createElement('canvas');
                try {
                    canvas.width = width; canvas.height = rows;
                    if (!canvas.getContext('2d')) throw new Error('canvas');
                    const rendering = render(doc.body, {
                        canvas, width: widthCss, height: rows / scale, x: 0, y: y / scale, scale,
                        windowWidth: 752, windowHeight: 1024, scrollX: 0, scrollY: 0,
                        foreignObjectRendering: false, allowTaint: false, useCORS: false, proxy: null, signal,
                        imageTimeout: 15000, removeContainer: true, logging: false, backgroundColor: '#f5f7fb',
                        onclone: async clone => {
                            for (const face of fontFaces) clone.fonts.add(face);
                            await runtime.wait(clone.fonts.ready, signal);
                            await Promise.all(Array.from(clone.images).map(image => runtime.wait(image.decode(), signal)));
                        }
                    });
                    await runtime.wait(rendering.then(value => {
                        if (signal.aborted) { value.width = value.height = 0; check(); }
                        return value;
                    }), signal, 60000);
                    check();
                    if (canvas.width !== width || canvas.height !== rows) throw new Error('canvas');
                    const pixels = canvas.getContext('2d', {willReadFrequently: true}).getImageData(0, 0, width, rows).data;
                    const stride = width * 4;
                    // 每批只保留少量滤波行；PNG Sub 滤波避免纯色/文字长图产生巨量输出。
                    for (let row = 0; row < rows; row += 32) {
                        check();
                        const count = Math.min(32, rows - row);
                        const filtered = new Uint8Array((stride + 1) * count);
                        for (let r = 0; r < count; r++) {
                            const offset = (row + r) * stride;
                            const target = r * (stride + 1);
                            filtered[target] = 1;
                            for (let column = 0; column < stride; column++)
                                filtered[target + 1 + column] = (pixels[offset + column] - (column < 4 ? 0 : pixels[offset + column - 4])) & 255;
                        }
                        await runtime.wait(writer.write(filtered), signal, 60000);
                        writtenRows += count;
                    }
                } finally { canvas.width = canvas.height = 0; }
                await yieldToBrowser();
            }
            if (writtenRows !== height) throw new Error('encode');
            await runtime.wait(writer.close(), signal, 60000);
            await runtime.wait(drain, signal, 60000);
            if (drainError) throw drainError;
            chunks.push(pngChunk('IEND', new Uint8Array(0)));
            const blob = new Blob(chunks, {type: 'image/png'});
            if (!blob.size || !compressedSize) throw new Error('encode');
            return blob;
        };
        (async () => {
            try {
                let module;
                try { module = await runtime.wait(import('html2canvas-pro'), signal); } catch { throw new Error('assets'); }
                const render = module.default;
                if (typeof render !== 'function') throw new Error('assets');
                frame = document.createElement('iframe');
                frame.setAttribute('sandbox', 'allow-same-origin');
                frame.setAttribute('aria-hidden', 'true'); frame.tabIndex = -1;
                frame.style.cssText = 'position:fixed;left:-100000px;top:0;width:752px;height:1024px;border:0;pointer-events:none';
                const loaded = new Promise((resolve, reject) => {
                    frame.onload = resolve; frame.onerror = () => reject(new Error('assets'));
                });
                frame.srcdoc = html;
                document.body.appendChild(frame);
                await runtime.wait(loaded, signal);
                const doc = frame.contentDocument;
                if (!doc || !doc.body || !doc.querySelector('.page')) throw new Error('assets');
                const layout = doc.createElement('style');
                layout.textContent = 'html{overflow:hidden}body{width:752px;min-height:0}' +
                    '.content{overflow-wrap:anywhere}.content table{max-width:100%;table-layout:fixed}' +
                    '.content pre{white-space:pre-wrap;overflow-wrap:anywhere}.content img{max-width:100%}' +
                    'img[eeimg="1"]{display:inline-block;margin:0 .12em}img[eeimg="2"]{display:block;margin:16px auto}';
                doc.head.appendChild(layout);
                addFootnotes(doc);
                await prepareResources(doc);
                const blob = await encode(doc, render);
                check();
                const warning = missingImages || missingMath
                    ? t('注意：', 'Notice: ') + missingImages + t(' 张图片和 ', ' images and ') + missingMath +
                        t(' 个公式未能读取或绘制，图内已标记并保留公式原文；不是完整资源副本。',
                            ' formulas could not be loaded or rendered. They are marked in the image; formula source is preserved. This is not a complete resource copy.')
                    : '';
                panel.ready(blob, fileName, warning);
                const result = await panel.result;
                done(result.cancelled ? 0 : 1, result.message);
            } catch (error) {
                if (signal.aborted) done(0, '');
                else done(-1, runtime.errorText(error, language));
            } finally {
                controller.abort();
                if (writer) { await writer.abort().catch(() => {}); writer.releaseLock(); }
                if (drain) await drain;
                for (const face of fontFaces) {
                    document.fonts.delete(face);
                    if (frame && frame.contentDocument) frame.contentDocument.fonts.delete(face);
                }
                if (frame) { frame.onload = frame.onerror = null; frame.remove(); }
                for (const url of objectUrls) URL.revokeObjectURL(url);
                panel.dispose();
            }
        })();
        return {abort: () => controller.abort()};
    }""",
)
private external fun renderWebArticleImage(
    runtime: JsAny,
    html: String,
    fileName: String,
    language: String,
    isActive: () -> Boolean,
    done: (Int, String) -> Unit,
): WebImageOperation
