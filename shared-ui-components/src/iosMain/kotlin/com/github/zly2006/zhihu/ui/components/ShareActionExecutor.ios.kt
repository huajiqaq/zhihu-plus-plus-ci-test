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

package com.github.zly2006.zhihu.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.uikit.LocalUIViewController
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.platform.rememberPlainTextClipboard
import com.github.zly2006.zhihu.platform.rememberUserMessageSink
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationState.UIApplicationStateActive
import platform.UIKit.endEditing
import platform.UIKit.popoverPresentationController

@Composable
@OptIn(ExperimentalForeignApi::class)
actual fun rememberShareActionExecutor(): ShareActionExecutor {
    val host = LocalUIViewController.current
    val copyPlainText = rememberPlainTextClipboard()
    val messages = rememberUserMessageSink()
    return remember(host, copyPlainText, messages) {
        object : ShareActionExecutor {
            override fun invoke(action: ShareAction, content: NavDestination, shareText: String) {
                if (action == ShareAction.CopyLink) {
                    copyPlainText(WidgetsStrings.link, shareText)
                    messages.showMessage(WidgetsStrings.linkCopied)
                    return
                }
                NSOperationQueue.mainQueue.addOperationWithBlock {
                    if (
                        UIApplication.sharedApplication.applicationState != UIApplicationStateActive ||
                        host.view.window == null ||
                        host.isBeingDismissed() ||
                        host.isBeingPresented() ||
                        host.presentedViewController != null
                    ) {
                        messages.showShortMessage(WidgetsStrings.systemShareUnavailable)
                        return@addOperationWithBlock
                    }
                    host.view.endEditing(true)
                    val controller = UIActivityViewController(activityItems = listOf(shareText), applicationActivities = null)
                    if (action == ShareAction.DirectShare) controller.title = getShareTitle(content)
                    /** iPad 的分享面板必须锚定当前窗口，不能依赖全局 keyWindow。 */
                    controller.popoverPresentationController?.let { popover ->
                        popover.sourceView = host.view
                        popover.sourceRect = host.view.bounds.useContents {
                            CGRectMake(origin.x + size.width / 2, origin.y + size.height / 2, 1.0, 1.0)
                        }
                        popover.permittedArrowDirections = 0uL
                    }
                    controller.completionWithItemsHandler = { _, _, _, error ->
                        if (error != null) messages.showShortMessage(WidgetsStrings.systemShareFailed)
                    }
                    host.presentViewController(controller, animated = true, completion = null)
                }
            }
        }
    }
}
